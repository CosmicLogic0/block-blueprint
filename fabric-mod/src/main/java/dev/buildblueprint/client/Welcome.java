package dev.buildblueprint.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * New players: a short chat line a few seconds after joining a world saying which key opens Build Blueprint.
 * It comes back on the next joins (at most 3) until the player has opened the menu once, so it isn't lost in chat.
 */
public final class Welcome {
    private Welcome() {}

    /** CosmicLogic's Discord: build submissions for the free Templates, help, ideas. */
    public static final String DISCORD = "discord.gg/xD6zRFZ87P";

    private static int wait;
    private static boolean shownThisWorld;

    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("welcome", () -> {
            if (mc.player == null) { wait = 0; shownThisWorld = false; return; }
            if (shownThisWorld || Settings.menuOpened || Settings.welcomeShown >= 3) return;
            if (++wait < 100) return;                       // 5 seconds in: after the join messages
            shownThisWorld = true;
            Settings.welcomeShown++;
            Settings.save();
            Chat.ok("Build Blueprint is ready - press Page Up to open it.");   // "Page Up" becomes the real menu key (Tr)
            Chat.say("Load a build file, pick a free build from Templates, or turn a picture into a build. Change the key in Options > Controls > Key Binds.");
            if (Settings.welcomeShown == 1) Chat.say("Post your builds on our Discord to get them added to Build Blueprint: " + DISCORD);   // only the first time
        }));
    }

    /** The player opened the menu: no more reminders. */
    public static void opened() {
        if (Settings.menuOpened) return;
        Settings.menuOpened = true;
        Settings.save();
    }

    /** The key that opens the menu, as the player sees it ("B", "Page Up"...). */
    public static String menuKey() { return KeyNames.menu; }
}
