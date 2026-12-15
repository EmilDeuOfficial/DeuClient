//! Kleiner Leser/Schreiber fuer Minecrafts NBT-Format (gzip), z. B. level.dat.

use crate::errors::{err, R};
use std::io::{Read, Write};
use std::path::Path;

#[derive(Clone, Debug)]
pub enum Tag {
    Byte(i8),
    Short(i16),
    Int(i32),
    Long(i64),
    Float(f32),
    Double(f64),
    ByteArray(Vec<u8>),
    /// Rohbytes einschliesslich der 4-Byte-Laenge (Int- und Long-Felder bleiben unveraendert)
    IntArray(Vec<u8>),
    LongArray(Vec<u8>),
    /// "modified UTF-8" als Rohbytes
    Str(Vec<u8>),
    List(u8, Vec<Tag>),
    Compound(Vec<(String, Tag)>),
}

pub struct NbtFile {
    pub name: String,
    pub root: Tag,
}

struct Reader<'a> {
    d: &'a [u8],
    pos: usize,
}

impl<'a> Reader<'a> {
    fn take(&mut self, n: usize) -> R<&'a [u8]> {
        if self.pos + n > self.d.len() {
            return err("Beschädigte NBT-Datei");
        }
        let s = &self.d[self.pos..self.pos + n];
        self.pos += n;
        Ok(s)
    }
    fn u8(&mut self) -> R<u8> {
        Ok(self.take(1)?[0])
    }
    fn u16(&mut self) -> R<usize> {
        let b = self.take(2)?;
        Ok(u16::from_be_bytes([b[0], b[1]]) as usize)
    }
    fn i32(&mut self) -> R<i32> {
        let b = self.take(4)?;
        Ok(i32::from_be_bytes([b[0], b[1], b[2], b[3]]))
    }
    fn name(&mut self) -> R<String> {
        let n = self.u16()?;
        Ok(self.take(n)?.iter().map(|&b| b as char).collect())
    }
    fn payload(&mut self, t: u8, depth: usize) -> R<Tag> {
        if depth > 512 {
            return err("Beschädigte NBT-Datei");
        }
        Ok(match t {
            1 => Tag::Byte(self.take(1)?[0] as i8),
            2 => Tag::Short(i16::from_be_bytes(self.take(2)?.try_into().unwrap())),
            3 => Tag::Int(self.i32()?),
            4 => Tag::Long(i64::from_be_bytes(self.take(8)?.try_into().unwrap())),
            5 => Tag::Float(f32::from_be_bytes(self.take(4)?.try_into().unwrap())),
            6 => Tag::Double(f64::from_be_bytes(self.take(8)?.try_into().unwrap())),
            7 | 11 | 12 => {
                let start = self.pos;
                let count = self.i32()?;
                if count < 0 {
                    return err("Beschädigte NBT-Datei");
                }
                let width = if t == 7 { 1 } else if t == 11 { 4 } else { 8 };
                self.take(count as usize * width)?;
                let raw = self.d[start..self.pos].to_vec();
                match t {
                    7 => Tag::ByteArray(raw),
                    11 => Tag::IntArray(raw),
                    _ => Tag::LongArray(raw),
                }
            }
            8 => {
                let n = self.u16()?;
                Tag::Str(self.take(n)?.to_vec())
            }
            9 => {
                let elem = self.u8()?;
                let count = self.i32()?;
                let mut list = Vec::new();
                for _ in 0..count.max(0) {
                    list.push(self.payload(elem, depth + 1)?);
                }
                Tag::List(elem, list)
            }
            10 => {
                let mut map = Vec::new();
                loop {
                    let t = self.u8()?;
                    if t == 0 {
                        break;
                    }
                    let key = self.name()?;
                    map.push((key, self.payload(t, depth + 1)?));
                }
                Tag::Compound(map)
            }
            _ => return err(format!("Unbekannter NBT-Typ {t}")),
        })
    }
}

pub fn parse(data: &[u8]) -> R<NbtFile> {
    let mut r = Reader { d: data, pos: 0 };
    if r.u8()? != 10 {
        return err("Keine NBT-Datei");
    }
    let name = r.name()?;
    let root = r.payload(10, 0)?;
    Ok(NbtFile { name, root })
}

fn type_id(t: &Tag) -> u8 {
    match t {
        Tag::Byte(_) => 1,
        Tag::Short(_) => 2,
        Tag::Int(_) => 3,
        Tag::Long(_) => 4,
        Tag::Float(_) => 5,
        Tag::Double(_) => 6,
        Tag::ByteArray(_) => 7,
        Tag::Str(_) => 8,
        Tag::List(..) => 9,
        Tag::Compound(_) => 10,
        Tag::IntArray(_) => 11,
        Tag::LongArray(_) => 12,
    }
}

fn write_payload(out: &mut Vec<u8>, t: &Tag) {
    match t {
        Tag::Byte(v) => out.push(*v as u8),
        Tag::Short(v) => out.extend(v.to_be_bytes()),
        Tag::Int(v) => out.extend(v.to_be_bytes()),
        Tag::Long(v) => out.extend(v.to_be_bytes()),
        Tag::Float(v) => out.extend(v.to_be_bytes()),
        Tag::Double(v) => out.extend(v.to_be_bytes()),
        Tag::ByteArray(r) | Tag::IntArray(r) | Tag::LongArray(r) => out.extend(r),
        Tag::Str(b) => {
            out.extend((b.len() as u16).to_be_bytes());
            out.extend(b);
        }
        Tag::List(elem, list) => {
            out.push(*elem);
            out.extend((list.len() as i32).to_be_bytes());
            for t in list {
                write_payload(out, t);
            }
        }
        Tag::Compound(map) => {
            for (k, v) in map {
                out.push(type_id(v));
                let kb: Vec<u8> = k.chars().map(|c| c as u32 as u8).collect();
                out.extend((kb.len() as u16).to_be_bytes());
                out.extend(kb);
                write_payload(out, v);
            }
            out.push(0);
        }
    }
}

pub fn to_bytes(f: &NbtFile) -> Vec<u8> {
    let mut out = vec![10u8];
    let nb: Vec<u8> = f.name.chars().map(|c| c as u32 as u8).collect();
    out.extend((nb.len() as u16).to_be_bytes());
    out.extend(nb);
    write_payload(&mut out, &f.root);
    out
}

pub fn read_file(file: &Path) -> R<NbtFile> {
    let raw = std::fs::read(file)?;
    let mut data = Vec::new();
    flate2::read::GzDecoder::new(&raw[..]).read_to_end(&mut data)?;
    parse(&data)
}

/// Schreibt erst in eine Nebendatei; die bisherige Fassung bleibt als Sicherung erhalten
pub fn write_file(file: &Path, nbt: &NbtFile, backup: Option<&Path>) -> R<()> {
    let tmp = file.with_extension("deu-tmp");
    let mut enc = flate2::write::GzEncoder::new(Vec::new(), flate2::Compression::default());
    enc.write_all(&to_bytes(nbt))?;
    std::fs::write(&tmp, enc.finish()?)?;
    if let Some(b) = backup {
        if file.exists() {
            let _ = std::fs::copy(file, b);
        }
    }
    if file.exists() {
        std::fs::remove_file(file)?;
    }
    std::fs::rename(&tmp, file)?;
    Ok(())
}

/* ---------------- Zugriff ---------------- */

impl Tag {
    pub fn get(&self, key: &str) -> Option<&Tag> {
        match self {
            Tag::Compound(m) => m.iter().find(|(k, _)| k == key).map(|(_, v)| v),
            _ => None,
        }
    }
    pub fn get_mut(&mut self, key: &str) -> Option<&mut Tag> {
        match self {
            Tag::Compound(m) => m.iter_mut().find(|(k, _)| k == key).map(|(_, v)| v),
            _ => None,
        }
    }
    pub fn set(&mut self, key: &str, value: Tag) {
        if let Tag::Compound(m) = self {
            if let Some(slot) = m.iter_mut().find(|(k, _)| k == key) {
                slot.1 = value;
            } else {
                m.push((key.to_string(), value));
            }
        }
    }
    pub fn has(&self, key: &str) -> bool {
        self.get(key).is_some()
    }
    pub fn compound(&self, key: &str) -> Option<&Tag> {
        self.get(key).filter(|t| matches!(t, Tag::Compound(_)))
    }
    pub fn number(&self) -> Option<i64> {
        match self {
            Tag::Byte(v) => Some(*v as i64),
            Tag::Short(v) => Some(*v as i64),
            Tag::Int(v) => Some(*v as i64),
            Tag::Long(v) => Some(*v),
            _ => None,
        }
    }
    /// Zahl setzen und den vorhandenen Typ (Byte oder Int) beibehalten
    pub fn set_number(&mut self, key: &str, value: i64, fallback_byte: bool) {
        let byte = match self.get(key) {
            Some(Tag::Byte(_)) => true,
            Some(Tag::Int(_)) => false,
            _ => fallback_byte,
        };
        self.set(key, if byte { Tag::Byte(value as i8) } else { Tag::Int(value as i32) });
    }
    /// Java speichert Text in "modified UTF-8"
    pub fn string(&self) -> Option<String> {
        let Tag::Str(b) = self else { return None };
        let mut units: Vec<u16> = Vec::new();
        let mut i = 0;
        while i < b.len() {
            let c = b[i] as u16;
            if c < 0x80 {
                units.push(c);
                i += 1;
            } else if c & 0xe0 == 0xc0 && i + 1 < b.len() {
                units.push(((c & 0x1f) << 6) | (b[i + 1] as u16 & 0x3f));
                i += 2;
            } else if i + 2 < b.len() {
                units.push(((c & 0x0f) << 12) | ((b[i + 1] as u16 & 0x3f) << 6) | (b[i + 2] as u16 & 0x3f));
                i += 3;
            } else {
                break;
            }
        }
        Some(String::from_utf16_lossy(&units))
    }
}

pub fn string_tag(value: &str) -> Tag {
    let mut bytes = Vec::new();
    for c in value.encode_utf16() {
        if c > 0 && c < 0x80 {
            bytes.push(c as u8);
        } else if c < 0x800 {
            bytes.push(0xc0 | (c >> 6) as u8);
            bytes.push(0x80 | (c & 0x3f) as u8);
        } else {
            bytes.push(0xe0 | (c >> 12) as u8);
            bytes.push(0x80 | ((c >> 6) & 0x3f) as u8);
            bytes.push(0x80 | (c & 0x3f) as u8);
        }
    }
    Tag::Str(bytes)
}
