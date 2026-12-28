package com.ratmaster.tools;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class RatMasterTools implements ClientModInitializer {
    private static final MinecraftClient MC = MinecraftClient.getInstance();
    private static final Pattern PAYMENT = Pattern.compile("^\\s*(.+?)\\s+paid you\\s+\\$([0-9][0-9,.]*)([KMBT]?)\\.?\\s*$", Pattern.CASE_INSENSITIVE);
    private static KeyBinding openMenu;
    public static boolean visualsEnabled = true;
    public static String selectedTier = "RAT GOD";
    public static String lastPayment = "Waiting for a payment...";
    public static long lastAmount = 0;
    public static String lastDonor = "";
    public static long visualUntil = 0;
    public static int visualTicks = 0;

    @Override public void onInitializeClient() {
        openMenu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ratmastertools.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_U,
                "category.ratmastertools"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenu.wasPressed()) client.setScreen(new RatMasterScreen());
            if (visualTicks > 0) visualTicks--;
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> detectPayment(message.getString()));
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) ->
                detectPayment(message.getString()));
    }

    private static void detectPayment(String raw) {
        Matcher m = PAYMENT.matcher(raw);
        if (!m.matches()) return;
        String donor = m.group(1).trim();
        String digits = m.group(2).replace(",", "").replace(".", "");
        String suffix = m.group(3).toUpperCase(Locale.ROOT);
        double base;
        try { base = Double.parseDouble(digits); } catch (NumberFormatException ignored) { return; }
        long amount = (long) (base * switch (suffix) {
            case "K" -> 1_000d; case "M" -> 1_000_000d; case "B" -> 1_000_000_000d;
            case "T" -> 1_000_000_000_000d; default -> 1d;
        });
        lastDonor = donor; lastAmount = amount;
        lastPayment = donor + " paid you $" + m.group(2) + suffix;
        if (!visualsEnabled) return;
        selectedTier = tierFor(amount);
        visualTicks = selectedTier.equals("RAT GOD") ? 20 * 14 : selectedTier.equals("BLACK HOLE") ? 20 * 10 : 20 * 7;
        visualUntil = System.currentTimeMillis() + visualTicks * 50L;
        if (MC.player != null) MC.player.sendMessage(Text.literal("§d[RatMaster Tools] §f" + donor + " → §e$" + m.group(2) + suffix + " §7| §b" + selectedTier), false);
    }

    private static String tierFor(long amount) {
        if (amount >= 31_000_000L) return "RAT GOD";
        if (amount >= 12_000_000L) return "NUKE TRIBUTE";
        if (amount >= 11_000_000L) return "BLACK HOLE";
        if (amount >= 1_000_000L) return "EXTREME FIREWORKS";
        if (amount >= 100_000L) return "TOXIC";
        return "NO TIER";
    }

    public static void testSelected() {
        if (!visualsEnabled) { visualsEnabled = true; }
        long sample = switch (selectedTier) {
            case "TOXIC" -> 100_000L; case "EXTREME FIREWORKS" -> 1_000_000L;
            case "BLACK HOLE" -> 11_000_000L; case "NUKE TRIBUTE" -> 12_000_000L;
            default -> 31_000_000L;
        };
        lastDonor = "TEST MODE"; lastAmount = sample;
        visualTicks = selectedTier.equals("RAT GOD") ? 20 * 14 : selectedTier.equals("BLACK HOLE") ? 20 * 10 : 20 * 7;
        visualUntil = System.currentTimeMillis() + visualTicks * 50L;
        lastPayment = "TEST — " + selectedTier;
    }

    public static class RatMasterScreen extends Screen {
        private RatMasterScreen() { super(Text.literal("RatMaster Tools")); }
        @Override protected void init() {
            int cx = width / 2, y = height / 2 - 58;
            addDrawableChild(net.minecraft.client.gui.widget.ButtonWidget.builder(
                    Text.literal("Visuals: " + (visualsEnabled ? "ON" : "OFF")), b -> {
                        visualsEnabled = !visualsEnabled; b.setMessage(Text.literal("Visuals: " + (visualsEnabled ? "ON" : "OFF")));
                    }).dimensions(cx - 100, y, 200, 20).build());
            addDrawableChild(net.minecraft.client.gui.widget.ButtonWidget.builder(
                    Text.literal("Tier: " + selectedTier + "  (click to cycle)"), b -> {
                        String[] tiers = {"TOXIC", "EXTREME FIREWORKS", "BLACK HOLE", "NUKE TRIBUTE", "RAT GOD"};
                        int i = 0; for (int n = 0; n < tiers.length; n++) if (tiers[n].equals(selectedTier)) i = n;
                        selectedTier = tiers[(i + 1) % tiers.length]; b.setMessage(Text.literal("Tier: " + selectedTier + "  (click to cycle)"));
                    }).dimensions(cx - 100, y + 26, 200, 20).build());
            addDrawableChild(net.minecraft.client.gui.widget.ButtonWidget.builder(
                    Text.literal("TEST SELECTED VISUAL"), b -> testSelected())
                    .dimensions(cx - 100, y + 52, 200, 24).build());
            addDrawableChild(net.minecraft.client.gui.widget.ButtonWidget.builder(Text.literal("Done"), b -> close())
                    .dimensions(cx - 100, y + 84, 200, 20).build());
        }
        @Override public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            renderBackground(ctx, mouseX, mouseY, delta);
            ctx.drawCenteredTextWithShadow(textRenderer, "RATMASTER TOOLS", width / 2, height / 2 - 91, 0x55FFFF);
            ctx.drawCenteredTextWithShadow(textRenderer, "Incoming chat payments:", width / 2, height / 2 + 48, 0xFFFFFF);
            ctx.drawCenteredTextWithShadow(textRenderer, lastPayment, width / 2, height / 2 + 61, 0xAAAAAA);
            super.render(ctx, mouseX, mouseY, delta);
        }
        @Override public boolean shouldPause() { return false; }
    }
}
