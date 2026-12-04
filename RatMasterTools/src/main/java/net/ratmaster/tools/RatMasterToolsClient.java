package net.ratmaster.tools;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class RatMasterToolsClient implements ClientModInitializer {
    private static final Pattern INCOMING = Pattern.compile(
            "^\\s*(\\w{1,16})\\s+paid you\\s+\\$\\s*([0-9,.]+)\\s*([KMBT]?)\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OUTGOING = Pattern.compile(
            "^\\s*You paid\\s+(\\w{1,16})\\s+\\$\\s*([0-9,.]+)\\s*([KMBT]?)\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final List<Transaction> transactions = new ArrayList<>();
    private final Set<String> blacklist = new LinkedHashSet<>();
    private Path dataFile;
    private boolean auctionActive = false;
    private long auctionEndsAt = 0L;
    private long minimumBid = 1L;
    private String highestBidder = "";
    private long highestBid = 0L;
    private long lastCountdownNotice = 0L;

    @Override
    public void onInitializeClient() {
        dataFile = MinecraftClient.getInstance().runDirectory.toPath()
                .resolve("config").resolve("ratmastertools-transactions.tsv");
        loadTransactions();

        ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
            String trimmed = command.trim();
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (lower.equals("ratmaster3321 pd")) {
                showDashboard();
                return false;
            }
            if (lower.equals("ratmaster3321 pd history")) {
                showHistory();
                return false;
            }
            if (lower.equals("ratmaster3321 ac") || lower.equals("ratmaster3321 ac start")) {
                startAuction(1L);
                return false;
            }
            if (lower.startsWith("ratmaster3321 ac ")) {
                handleAuctionCommand(trimmed.substring("ratmaster3321 ac ".length()).trim());
                return false;
            }

            Matcher payment = OUTGOING.matcher(trimmed);
            if (payment.matches()) {
                long amount = parseAmount(payment.group(2), payment.group(3));
                if (amount > 0) {
                    record(new Transaction(System.currentTimeMillis(), "SENT",
                            payment.group(1), amount));
                }
            }
            return true;
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) ->
                handlePaymentMessage(message.getString()));
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) ->
                handlePaymentMessage(message.getString()));

        ClientTickEvents.END_CLIENT_TICK.register(client -> tickAuction());
        info("Loaded. Try /ratmaster3321 pd or /ratmaster3321 ac");
    }

    private void handlePaymentMessage(String raw) {
        String line = raw.replaceAll("§[0-9A-FK-ORa-fk-or]", "").trim();
        Matcher incoming = INCOMING.matcher(line);
        if (!incoming.matches()) return;

        String player = incoming.group(1);
        long amount = parseAmount(incoming.group(2), incoming.group(3));
        if (amount <= 0) return;

        record(new Transaction(System.currentTimeMillis(), "RECEIVED", player, amount));

        if (auctionActive && !blacklist.contains(player.toLowerCase(Locale.ROOT))
                && amount >= minimumBid && amount > highestBid) {
            highestBid = amount;
            highestBidder = player;
            info("New top bid: " + player + " — " + money(amount));
        }
    }

    private void handleAuctionCommand(String args) {
        String[] parts = args.split("\\s+", 2);
        String action = parts[0].toLowerCase(Locale.ROOT);
        String value = parts.length > 1 ? parts[1].trim() : "";

        switch (action) {
            case "start" -> startAuction(value.isBlank() ? 1L : parseUserAmount(value));
            case "stop" -> finishAuction("stopped");
            case "status" -> showAuctionStatus();
            case "blacklist" -> {
                if (value.isBlank()) { info("Usage: /ratmaster3321 ac blacklist <player>"); return; }
                blacklist.add(value.toLowerCase(Locale.ROOT));
                info("Blacklisted " + value + " for auction bids.");
            }
            case "unblacklist" -> {
                if (value.isBlank()) { info("Usage: /ratmaster3321 ac unblacklist <player>"); return; }
                blacklist.remove(value.toLowerCase(Locale.ROOT));
                info("Removed " + value + " from the blacklist.");
            }
            default -> info("Auction commands: start [minimum], stop, status, blacklist <player>, unblacklist <player>");
        }
    }

    private void startAuction(long min) {
        minimumBid = Math.max(1L, min);
        auctionActive = true;
        auctionEndsAt = System.currentTimeMillis() + 60_000L;
        highestBid = 0L;
        highestBidder = "";
        lastCountdownNotice = 0L;
        info("60-second auction started! Minimum qualifying payment: " + money(minimumBid));
    }

    private void tickAuction() {
        if (!auctionActive) return;
        long now = System.currentTimeMillis();
        long remaining = Math.max(0L, (auctionEndsAt - now + 999L) / 1000L);
        if (remaining <= 0) {
            finishAuction("finished");
            return;
        }
        if (remaining <= 10 && remaining != lastCountdownNotice) {
            lastCountdownNotice = remaining;
            info("Auction ends in " + remaining + "s");
        }
    }

    private void finishAuction(String reason) {
        if (!auctionActive) {
            info("No auction is currently running.");
            return;
        }
        auctionActive = false;
        if (highestBidder.isBlank()) {
            info("Auction " + reason + ". No qualifying bids were detected.");
        } else {
            info("Auction " + reason + "! Winner: " + highestBidder
                    + " with " + money(highestBid) + ".");
        }
    }

    private void showAuctionStatus() {
        if (!auctionActive) { info("No auction is running."); return; }
        long seconds = Math.max(0L, (auctionEndsAt - System.currentTimeMillis() + 999L) / 1000L);
        info("Auction: " + seconds + "s left | Minimum: " + money(minimumBid)
                + " | Top: " + (highestBidder.isBlank() ? "No bids" : highestBidder + " — " + money(highestBid)));
    }

    private void showDashboard() {
        long sent = 0L, received = 0L;
        for (Transaction tx : transactions) {
            if (tx.direction.equals("SENT")) sent = safeAdd(sent, tx.amount);
            else received = safeAdd(received, tx.amount);
        }
        long net = received - sent;
        info("§6§lRatMasterTools — Profit Tracker");
        info("§cSent: " + money(sent) + "  §aReceived: " + money(received));
        info((net >= 0 ? "§aNet profit: " : "§cNet: ") + money(net));
        info("Transactions saved: " + transactions.size() + " | Use /ratmaster3321 pd history");
    }

    private void showHistory() {
        info("§6§lRecent transactions (newest first)");
        int shown = 0;
        for (int i = transactions.size() - 1; i >= 0 && shown < 8; i--, shown++) {
            Transaction tx = transactions.get(i);
            String direction = tx.direction.equals("SENT") ? "§cSent" : "§aReceived";
            info(direction + " " + money(tx.amount) + " " + (tx.direction.equals("SENT") ? "to " : "from ")
                    + tx.player + " §7(" + TIME_FORMAT.format(Instant.ofEpochMilli(tx.time)) + ")");
        }
        if (shown == 0) info("No transactions recorded yet.");
    }

    private void record(Transaction tx) {
        transactions.add(tx);
        if (transactions.size() > 5000) transactions.remove(0);
        saveTransactions();
    }

    private void loadTransactions() {
        try {
            Files.createDirectories(dataFile.getParent());
            if (!Files.exists(dataFile)) return;
            for (String line : Files.readAllLines(dataFile, StandardCharsets.UTF_8)) {
                String[] p = line.split("\\t", 4);
                if (p.length != 4) continue;
                transactions.add(new Transaction(Long.parseLong(p[0]), p[1], p[2], Long.parseLong(p[3])));
            }
        } catch (Exception e) {
            System.err.println("[RatMasterTools] Could not load transaction history: " + e.getMessage());
        }
    }

    private void saveTransactions() {
        try {
            Files.createDirectories(dataFile.getParent());
            List<String> lines = new ArrayList<>();
            for (Transaction tx : transactions) {
                lines.add(tx.time + "\t" + tx.direction + "\t" + tx.player + "\t" + tx.amount);
            }
            Files.write(dataFile, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[RatMasterTools] Could not save transaction history: " + e.getMessage());
        }
    }

    private static long parseUserAmount(String raw) {
        Matcher m = Pattern.compile("(?i)^([0-9,.]+)\\s*([KMBT]?)$").matcher(raw.trim());
        if (!m.matches()) return 1L;
        return parseAmount(m.group(1), m.group(2));
    }

    private static long parseAmount(String number, String suffix) {
        try {
            double value = Double.parseDouble(number.replace(",", ""));
            double multiplier = switch (suffix.toUpperCase(Locale.ROOT)) {
                case "K" -> 1_000d;
                case "M" -> 1_000_000d;
                case "B" -> 1_000_000_000d;
                case "T" -> 1_000_000_000_000d;
                default -> 1d;
            };
            return (long) Math.min(Long.MAX_VALUE, value * multiplier);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static long safeAdd(long a, long b) {
        try { return Math.addExact(a, b); } catch (ArithmeticException e) { return Long.MAX_VALUE; }
    }

    private static String money(long amount) {
        boolean negative = amount < 0;
        double value = Math.abs((double) amount);
        String suffix = "";
        if (value >= 1_000_000_000_000d) { value /= 1_000_000_000_000d; suffix = "T"; }
        else if (value >= 1_000_000_000d) { value /= 1_000_000_000d; suffix = "B"; }
        else if (value >= 1_000_000d) { value /= 1_000_000d; suffix = "M"; }
        else if (value >= 1_000d) { value /= 1_000d; suffix = "K"; }
        return (negative ? "-" : "") + String.format(Locale.US, "%.2f", value).replaceAll("\\.?0+$", "") + suffix;
    }

    private static void info(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) client.player.sendMessage(Text.literal(message), false);
    }

    private record Transaction(long time, String direction, String player, long amount) {}
}
