package eu.deusmp.deucore.compat;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.pipeline.variant.GuiRenderPipelineVariant;

/** Die Pipeline fuer Grafiken in der Oberflaeche (ab 26.4 eine eigene Art) */
public final class Pipelines {
    private Pipelines() {}

    public static final GuiPipeline GUI_TEXTURED = GuiPipeline.of(GuiRenderPipelineVariant.TEXTURED);
}
