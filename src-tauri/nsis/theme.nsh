; Dunkelgraues Setup passend zum Client (eingebunden ueber tauri.conf.json, "installerHooks"; die Vorlage steht in installer.nsi).
; Uebernommen aus dem frueheren Electron-Installer (installer/installer.nsh): NSIS faerbt mit MUI_BGCOLOR nur Kopfzeile und
; Abschlussseite; alle anderen Flaechen und Texte werden hier je Seite nachgefaerbt. Knoepfe nutzen das dunkle Windows-Design,
; der Ladebalken die Clientfarbe.
; Farben: Flaeche 1E1F22, Eingabefelder 2B2D31, Schrift E8E9EC, Balken 27D86A (in Windows-Reihenfolge BGR)

!define MUI_BGCOLOR "1E1F22"
!define MUI_TEXTCOLOR "E8E9EC"
!define MUI_INSTFILESPAGE_COLORS "E8E9EC 2B2D31"
!define MUI_CUSTOMFUNCTION_GUIINIT DeuGuiInit
!define MUI_CUSTOMFUNCTION_UNGUIINIT un.DeuGuiInit

; Fenster selbst: Versionszeile und helle Trennlinien werden ausgeblendet
!macro deuHide ID
  GetDlgItem $0 $HWNDPARENT ${ID}
  ShowWindow $0 0
!macroend

; Knopf im dunklen Windows-Design. "DarkMode_DarkTheme" zeichnet ihn flach ohne hellen Rand;
; gibt es das auf dem Rechner nicht, wird das aeltere dunkle Design genommen (Windows 10 1809 und neuer).
!macro deuDarkButton HWND
  Push $1
  Push $2
  StrCpy $2 "DarkMode_Explorer"
  System::Call "uxtheme::OpenThemeData(p 0, w 'DarkMode_DarkTheme::Button') p .r1"
  ${If} $1 <> 0
    System::Call "uxtheme::CloseThemeData(p r1)"
    StrCpy $2 "DarkMode_DarkTheme"
  ${EndIf}
  System::Call "uxtheme::#133(p ${HWND}, i 1)"
  System::Call "uxtheme::SetWindowTheme(p ${HWND}, w r2, p 0)"
  SetCtlColors ${HWND} "E8E9EC" "1E1F22" ; Flaeche hinter den runden Ecken
  Pop $2
  Pop $1
!macroend

!macro deuGuiInit
  Push $0
  ; dunkles Design fuer dieses Programm erlauben (Zurueck, Weiter, Abbrechen)
  System::Call "uxtheme::#135(i 2)"
  GetDlgItem $0 $HWNDPARENT 1
  !insertmacro deuDarkButton $0
  GetDlgItem $0 $HWNDPARENT 2
  !insertmacro deuDarkButton $0
  GetDlgItem $0 $HWNDPARENT 3
  !insertmacro deuDarkButton $0
  System::Call "dwmapi::DwmSetWindowAttribute(p $HWNDPARENT, i 20, *i 1, i 4)"
  SetCtlColors $HWNDPARENT "E8E9EC" "1E1F22"
  !insertmacro deuHide 1028
  !insertmacro deuHide 1256
  !insertmacro deuHide 1035
  !insertmacro deuHide 1036
  !insertmacro deuHide 1045
  Pop $0
!macroend

; Helle Trennlinien (Static-Steuerelemente im Stil "geaetzte Linie") im Hauptfenster ausblenden

; Helfer fuer Installer und Deinstaller (Funktionsnamen mit und ohne "un.")
!macro deuDefinePaint PFX
Function ${PFX}DeuHideLines
  Push $R0
  Push $R1
  Push $R2
  System::Call "user32::GetWindow(p $HWNDPARENT, i 5) p .R0"
  ${While} $R0 <> 0
    System::Call "user32::GetClassName(p R0, t .R1, i 64)"
    ${If} $R1 == "Static"
      System::Call "user32::GetWindowLong(p R0, i -16) i .R2"
      IntOp $R2 $R2 & 0x1F
      ${If} $R2 = 0x10
        ShowWindow $R0 0
      ${EndIf}
    ${EndIf}
    System::Call "user32::GetWindow(p R0, i 2) p .R0"
  ${EndWhile}
  ; Versionszeile des Installationssystems unten links
  GetDlgItem $R1 $HWNDPARENT 1028
  ShowWindow $R1 0
  GetDlgItem $R1 $HWNDPARENT 1256
  ShowWindow $R1 0
  Pop $R2
  Pop $R1
  Pop $R0
FunctionEnd
Function ${PFX}DeuPaint
  Exch $R9
  Push $R8
  Push $R7
  Push $R6
  SetCtlColors $R9 "E8E9EC" "1E1F22"
  System::Call "user32::GetWindow(p R9, i 5) p .R8"
  ${While} $R8 <> 0
    System::Call "user32::GetClassName(p R8, t .R7, i 64)"
    ${If} $R7 == "Static"
      SetCtlColors $R8 "E8E9EC" "1E1F22"
    ${ElseIf} $R7 == "Edit"
      !insertmacro deuDarkButton $R8 ; dunkler Feldrand statt des weissen
      SetCtlColors $R8 "E8E9EC" "2B2D31"
    ${ElseIf} $R7 == "Button"
      System::Call "user32::GetWindowLong(p R8, i -16) i .R6"
      IntOp $R6 $R6 & 0x0F
      ; Kontrollkaestchen, Auswahlknoepfe und Gruppenrahmen (2 bis 9), nicht die normalen Knoepfe
      ${If} $R6 = 7
        ShowWindow $R8 0 ; der Gruppenrahmen um die Ordnerauswahl hat eine helle Linie
      ${ElseIf} $R6 >= 2
      ${AndIf} $R6 <= 9
        ; ohne Windows-Design wird die Schriftfarbe uebernommen
        System::Call "uxtheme::SetWindowTheme(p R8, w ' ', w ' ')"
        SetCtlColors $R8 "E8E9EC" "1E1F22"
      ${EndIf}
      ${If} $R6 <= 1 ; "Durchsuchen" und "Details anzeigen"
        !insertmacro deuDarkButton $R8
      ${EndIf}
    ${ElseIf} $R7 == "msctls_progress32"
      System::Call "uxtheme::SetWindowTheme(p R8, w ' ', w ' ')"
      SendMessage $R8 1033 0 0x006AD827 ; Balkenfarbe
      SendMessage $R8 8193 0 0x00312D2B ; Hintergrund
    ${ElseIf} $R7 == "SysListView32"
      System::Call "uxtheme::SetWindowTheme(p R8, w 'DarkMode_Explorer', p 0)"
    ${EndIf}
    System::Call "user32::GetWindow(p R8, i 2) p .R8"
  ${EndWhile}
  Pop $R6
  Pop $R7
  Pop $R8
  Pop $R9
FunctionEnd
!macroend
!insertmacro deuDefinePaint ""
!insertmacro deuDefinePaint "un."

Function DeuGuiInit
  !insertmacro deuGuiInit
  Call DeuHideLines
FunctionEnd

Function un.DeuGuiInit
  !insertmacro deuGuiInit
FunctionEnd

; Alle Steuerelemente eines Fensters einfaerben. Aufruf: Push <Fenster>, Call DeuPaint

; Wird beim Oeffnen der Seiten Willkommen, Ordner und Installation aufgerufen
Function DeuShowPage
  Push $0
  Call DeuHideLines
  FindWindow $0 "#32770" "" $HWNDPARENT
  Push $0
  Call DeuPaint
  Pop $0
FunctionEnd

; ---------------------------------------------------------------------------------------------------------
; Abschlussseite: die zwei Windows-Kaestchen ("DeuClient ausfuehren", "Desktop-Verknuepfung") lassen sich nicht gruen
; faerben. Sie werden ausgeblendet und durch gruene Bilder mit Beschriftung ersetzt; ein Klick schaltet um und setzt
; zugleich den Zustand des versteckten Original-Kaestchens, das die Seite beim Beenden auswertet.
; ---------------------------------------------------------------------------------------------------------
Var DeuBmpOn
Var DeuBmpOff
Var DeuDlg
Var DeuFont
Var DeuOrig1
Var DeuBox1
Var DeuState1
Var DeuOrig2
Var DeuBox2
Var DeuState2
Var DeuTmp
Var DeuX
Var DeuY
Var DeuR
Var DeuB
Var DeuLbl

; Ersetzt das Original $DeuTmp: legt Bild ($DeuBox) und Beschriftung an; $DeuState bekommt den Anfangszustand
!macro deuReplaceCheck ORIG BOX STATE ONCLICK
  StrCpy $DeuTmp ${ORIG}
  SendMessage $DeuTmp 0xF0 0 0 ${STATE} ; BM_GETCHECK
  SendMessage $DeuTmp 0x31 0 0 $DeuFont ; WM_GETFONT
  System::Call '*(i,i,i,i)p.r1'
  System::Call 'user32::GetWindowRect(p $DeuTmp, p r1)'
  System::Call 'user32::MapWindowPoints(p 0, p $DeuDlg, p r1, i 2)'
  System::Call '*$1(i.s,i.s,i.s,i.s)'
  Pop $DeuX
  Pop $DeuY
  Pop $DeuR
  Pop $DeuB
  System::Free $1
  ShowWindow $DeuTmp 0
  ; Bild 16 x 16, Mitte des Originals
  IntOp $DeuB $DeuB - $DeuY
  IntOp $DeuB $DeuB / 2
  IntOp $DeuY $DeuY + $DeuB
  IntOp $DeuY $DeuY - 8
  ; Kaestchen optisch auf die Mitte der Kleinbuchstaben der Zeile (3 Pixel hoeher als die rechnerische Mitte)
  IntOp $DeuB $DeuY - 3
  StrCpy $4 "$DeuX"
  StrCpy $5 "$DeuB"
  StrCpy $4 "$4px"
  StrCpy $5 "$5px"
  nsDialogs::CreateControl STATIC 0x5000010E 0 "$4" "$5" 16px 16px ""
  Pop ${BOX}
  ${If} ${STATE} = 1
    SendMessage ${BOX} 0x172 0 $DeuBmpOn
  ${Else}
    SendMessage ${BOX} 0x172 0 $DeuBmpOff
  ${EndIf}
  ${NSD_OnClick} ${BOX} ${ONCLICK}
  ; Beschriftung rechts daneben (klickbar wie ein Kaestchen)
  System::Call 'user32::GetWindowTextLength(p $DeuTmp) i .r2'
  IntOp $2 $2 + 1
  System::Call 'user32::GetWindowText(p $DeuTmp, t .r3, i r2)'
  ; das Tastenkuerzel-Zeichen "&" gehoert nicht in die Beschriftung
  Push $3
  Call DeuStripAmp
  Pop $3
  IntOp $DeuX $DeuX + 24
  IntOp $DeuY $DeuY - 2
  IntOp $DeuR $DeuR - $DeuX
  StrCpy $4 "$DeuX"
  StrCpy $5 "$DeuY"
  StrCpy $6 "$DeuR"
  StrCpy $4 "$4px"
  StrCpy $5 "$5px"
  StrCpy $6 "$6px"
  nsDialogs::CreateControl STATIC 0x5000030B 0 "$4" "$5" "$6" 20px "$3"
  Pop $DeuLbl
  SendMessage $DeuLbl 0x30 $DeuFont 1 ; WM_SETFONT
  SetCtlColors $DeuLbl "E8E9EC" "1E1F22"
  ${NSD_OnClick} $DeuLbl ${ONCLICK}
!macroend

Function DeuToggle1
  ${If} $DeuState1 = 1
    StrCpy $DeuState1 0
    SendMessage $DeuBox1 0x172 0 $DeuBmpOff
  ${Else}
    StrCpy $DeuState1 1
    SendMessage $DeuBox1 0x172 0 $DeuBmpOn
  ${EndIf}
  SendMessage $DeuOrig1 0xF1 $DeuState1 0 ; BM_SETCHECK
FunctionEnd

Function DeuToggle2
  ${If} $DeuState2 = 1
    StrCpy $DeuState2 0
    SendMessage $DeuBox2 0x172 0 $DeuBmpOff
  ${Else}
    StrCpy $DeuState2 1
    SendMessage $DeuBox2 0x172 0 $DeuBmpOn
  ${EndIf}
  SendMessage $DeuOrig2 0xF1 $DeuState2 0
FunctionEnd

; Die Variablen $mui.FinishPage.* gibt es erst nach MUI_PAGE_FINISH: die Funktion wird deshalb danach per Makro angelegt
!macro deuDefineFinish
; Entfernt alle "&" aus einem Text (Stapel: Text rein, Text raus)
Function DeuStripAmp
  Exch $R0
  Push $R1
  Push $R2
  Push $R3
  StrCpy $R1 ""
  StrCpy $R2 0
  deuStripLoop:
  StrCpy $R3 $R0 1 $R2
  StrCmp $R3 "" deuStripDone
  StrCmp $R3 "&" deuStripSkip
  StrCpy $R1 "$R1$R3"
  deuStripSkip:
  IntOp $R2 $R2 + 1
  Goto deuStripLoop
  deuStripDone:
  StrCpy $R0 $R1
  Pop $R3
  Pop $R2
  Pop $R1
  Exch $R0
FunctionEnd
Function DeuShowFinish
  Push $0
  Push $1
  Push $2
  Push $3
  Push $4
  Push $5
  Push $6
  Call DeuHideLines
  !insertmacro deuHide 1035
  !insertmacro deuHide 1045
  !insertmacro deuHide 1046
  ; Dialog der Abschlussseite (nicht per FindWindow: es gibt mehrere #32770-Fenster, die Lage waere um die Kopfzeile verschoben)
  StrCpy $DeuDlg $mui.FinishPage
  Push $DeuDlg
  Call DeuPaint
  InitPluginsDir
  File "/oname=$PLUGINSDIR\chk-on.bmp" "${TAURIDIR}\nsis\chk-on.bmp"
  File "/oname=$PLUGINSDIR\chk-off.bmp" "${TAURIDIR}\nsis\chk-off.bmp"
  System::Call 'user32::LoadImage(p 0, t "$PLUGINSDIR\chk-on.bmp", i 0, i 0, i 0, i 0x10) p .s'
  Pop $DeuBmpOn
  System::Call 'user32::LoadImage(p 0, t "$PLUGINSDIR\chk-off.bmp", i 0, i 0, i 0, i 0x10) p .s'
  Pop $DeuBmpOff
  ; Kaestchen der Abschlussseite ("Programm starten" und das Readme-Kaestchen, hier "Desktop-Verknuepfung")
  StrCpy $DeuOrig1 $mui.FinishPage.Run
  StrCpy $DeuOrig2 $mui.FinishPage.ShowReadme
  ${If} $DeuOrig1 <> 0
    !insertmacro deuReplaceCheck $DeuOrig1 $DeuBox1 $DeuState1 DeuToggle1
  ${EndIf}
  ${If} $DeuOrig2 <> 0
    !insertmacro deuReplaceCheck $DeuOrig2 $DeuBox2 $DeuState2 DeuToggle2
  ${EndIf}
  Pop $6
  Pop $5
  Pop $4
  Pop $3
  Pop $2
  Pop $1
  Pop $0
FunctionEnd
!macroend

; vor der Abschlussseite: eigene Anzeigefunktion einhaengen
!macro NSIS_HOOK_PREFINISHPAGE
  !define MUI_PAGE_CUSTOMFUNCTION_SHOW DeuShowFinish
!macroend

; Vor der Installation: die alte Electron-Version (bis v1.4.13) still entfernen, sonst bleiben zwei Launcher
; nebeneinander installiert und die alte Version meldet das Update immer wieder. Spielstaende und Einstellungen
; liegen in %APPDATA%\.deuclient und bleiben unberuehrt.
!macro NSIS_HOOK_PREINSTALL
  Push $R0
  Push $R1
  Push $R2
  Push $R3
  Push $R4
  ReadRegStr $R0 HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\da7c811e-ccfb-5207-9d8f-4f5839c49721" "UninstallString"
  ${If} $R0 != ""
    ; Pfad der Uninstall-Datei aus "\"C:\...\Uninstall DeuClient.exe\" /currentuser" holen
    StrCpy $R1 $R0 1
    ${If} $R1 == '"'
      StrCpy $R0 $R0 "" 1
      StrCpy $R2 0
      deuOldCut:
      StrCpy $R1 $R0 1 $R2
      StrCmp $R1 "" deuOldCutDone
      StrCmp $R1 '"' deuOldCutDone
      IntOp $R2 $R2 + 1
      Goto deuOldCut
      deuOldCutDone:
      StrCpy $R0 $R0 $R2
    ${EndIf}
    ${If} ${FileExists} "$R0"
      ; Ordner = Pfad bis zum letzten Backslash
      StrCpy $R2 0
      StrCpy $R3 0
      deuOldDir:
      StrCpy $R1 $R0 1 $R2
      StrCmp $R1 "" deuOldDirDone
      StrCmp $R1 "\" 0 +2
      StrCpy $R3 $R2
      IntOp $R2 $R2 + 1
      Goto deuOldDir
      deuOldDirDone:
      StrCpy $R4 $R0 $R3
      ExecWait '"$R0" /S /currentuser _?=$R4'
      RMDir /r "$R4"
      DeleteRegKey HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\da7c811e-ccfb-5207-9d8f-4f5839c49721"
    ${EndIf}
  ${EndIf}
  Pop $R4
  Pop $R3
  Pop $R2
  Pop $R1
  Pop $R0
!macroend

; Startet der alte Updater (v1.4.13 und aelter) diesen Installer mit --force-run, startet der Launcher danach wieder
!macro NSIS_HOOK_POSTINSTALL
  ${GetOptions} $InstallerArgs "--force-run" $R0
  ${IfNot} ${Errors}
    Exec '"$INSTDIR\${MAINBINARYNAME}.exe"'
  ${EndIf}
!macroend
