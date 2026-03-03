package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client-side screen + callbacks for the transponder system. */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class RadarTransponderClient {

    private RadarTransponderClient() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> {
            // Hook Code/IFF callbacks.
            RadarTransponderFeature.ClientBridge.installCode((pos, code) -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.screen instanceof Screen s) {
                    BlockPos rp = s.getRadarPos();
                    if (rp != null && rp.equals(pos)) {
                        s.setCodeFromServer(code);
                    }
                }
            });

            RadarTransponderFeature.ClientBridge.installIff(RadarSlugFilterClient.Hud::setExternalFriendlyResult);
        });
    }

    public static final class Screen extends AbstractContainerScreen<RadarTransponderFeature.TransponderMenu> {

        private EditBox codeBox;
        private String lastServerCode = "";

        public Screen(RadarTransponderFeature.TransponderMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 176;
            this.imageHeight = 90;
        }

        /** Public accessor so callbacks can match incoming packets without touching protected fields. */
        public BlockPos getRadarPos() {
            return this.menu == null ? null : this.menu.radarPos;
        }

        @Override
        protected void init() {
            super.init();

            int left = this.leftPos;
            int top = this.topPos;

            this.codeBox = new EditBox(this.font, left + 12, top + 28, 152, 18, Component.literal("Code"));
            this.codeBox.setMaxLength(32);
            this.codeBox.setValue(lastServerCode == null ? "" : lastServerCode);
            this.addRenderableWidget(this.codeBox);

            this.addRenderableWidget(Button.builder(Component.literal("Save"), b -> {
                        String code = this.codeBox.getValue();
                        RadarTransponderFeature.NET.sendToServer(new RadarTransponderFeature.SetCodeC2S(menu.radarPos, code));
                    })
                    .bounds(left + 12, top + 52, 72, 18)
                    .build());

            this.addRenderableWidget(Button.builder(Component.literal("Clear"), b -> {
                        this.codeBox.setValue("");
                        RadarTransponderFeature.NET.sendToServer(new RadarTransponderFeature.SetCodeC2S(menu.radarPos, ""));
                    })
                    .bounds(left + 92, top + 52, 72, 18)
                    .build());

            // Pull current code from server.
            RadarTransponderFeature.NET.sendToServer(new RadarTransponderFeature.ReqCodeC2S(menu.radarPos));
        }

        void setCodeFromServer(String code) {
            this.lastServerCode = code == null ? "" : code;
            if (this.codeBox != null) {
                // Only overwrite if user hasn't typed something else.
                if (this.codeBox.getValue().isEmpty() || this.codeBox.getValue().equalsIgnoreCase(this.lastServerCode)) {
                    this.codeBox.setValue(this.lastServerCode);
                }
            }
        }

        @Override
        protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
            gg.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xAA000000);
            gg.drawString(font, "Transponder Code", leftPos + 12, topPos + 12, 0xFFFFFF, false);
        }

        @Override
        public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
            renderBackground(gg);
            super.render(gg, mouseX, mouseY, partialTick);
            renderTooltip(gg, mouseX, mouseY);
        }

        @Override
        protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
            // no-op
        }
    }
}
