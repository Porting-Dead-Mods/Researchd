package com.portingdeadmods.researchd.compat.ftblibrary;

import com.portingdeadmods.researchd.Researchd;
import com.portingdeadmods.researchd.api.client.ClientResearchdApi;
import dev.architectury.event.EventResult;
import dev.ftb.mods.ftblibrary.ui.CustomClickEvent;
import net.minecraft.resources.ResourceLocation;

public final class FTBLibraryCompat {
    public static final ResourceLocation OPEN_RESEARCH_SCREEN = Researchd.rl("open_research_screen");

    public static void init() {
        CustomClickEvent.EVENT.register(event -> {
            if (OPEN_RESEARCH_SCREEN.equals(event.id())) {
                ClientResearchdApi.openResearchScreen();
                return EventResult.interruptTrue();
            }
            return EventResult.pass();
        });
    }
}
