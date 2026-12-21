package dev.drape.mc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.drape.core.Library;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class DrapeClient implements ClientModInitializer {
    public static Library library;
    public static KeyMapping openKey;

    @Override
    public void onInitializeClient() {
        try {
            library = new Library(FabricLoader.getInstance().getConfigDir().resolve("drape"));
        } catch (IOException e) {
            throw new UncheckedIOException("Drape could not create its config folder", e);
        }
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("drape", "main"));
        openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.drape.open", InputConstants.Type.KEYSYM, InputConstants.KEY_K, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.consumeClick()) {
                if (client.screen == null) client.setScreen(new CapeScreen());
            }
            CapeTexture.tick();
        });
        // Textures can only be created once the game has started.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            try {
                CapeTexture.show(library.selected());
            } catch (IOException e) {
                System.err.println("[Drape] Saved cape could not be loaded: " + e.getMessage());
            }
        });
    }
}
