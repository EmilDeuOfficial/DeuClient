package eu.deusmp.deucore.mixin;

import java.util.LinkedHashSet;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.FolderRepositorySource;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Datapacks des Modpacks (Ordner "datapacks" neben "mods") gelten in jeder Welt, auch in neu erstellten.
 * Nur Repositories mit den Server-Packs sind gemeint; die Liste der Resourcepacks bleibt unberührt.
 */
@Mixin(PackRepository.class)
public class DatapackFolderMixin {
	@Shadow
	@Final
	@Mutable
	private Set<RepositorySource> sources;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void deucore$modpackDatapacks(RepositorySource[] given, CallbackInfo ci) {
		for (RepositorySource source : given) {
			if (source instanceof ServerPacksSource) {
				Set<RepositorySource> all = new LinkedHashSet<>(sources);
				// DEFAULT: neue Packs werden von selbst aktiviert, abschalten kann man sie pro Welt
				all.add(new FolderRepositorySource(FabricLoader.getInstance().getGameDir().resolve("datapacks"),
						PackType.SERVER_DATA, PackSource.DEFAULT, Minecraft.getInstance().directoryValidator()));
				sources = all;
				return;
			}
		}
	}
}
