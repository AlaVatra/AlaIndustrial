package dev.alaindustrial.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.alaindustrial.Industrialization;
import dev.alaindustrial.client.AlaClientConfig;
import dev.alaindustrial.client.dashboard.DashboardScreen;
import dev.alaindustrial.client.guide.GuideText;
import dev.alaindustrial.client.journal.JournalToast;
import dev.alaindustrial.client.screen.AlaConfigScreen;
import dev.alaindustrial.client.screen.tabs.PageText;
import dev.alaindustrial.gametest.visual.ShotRecorder;
import dev.alaindustrial.journal.JournalChapter;
import dev.alaindustrial.journal.JournalClientCache;
import dev.alaindustrial.journal.JournalItem;
import dev.alaindustrial.journal.JournalManifest;
import dev.alaindustrial.journal.JournalState;
import dev.alaindustrial.journal.JournalStore;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * The Engineer's Journal, photographed (MOD-1050, MOD-1053): a newcomer, a player half way, all chapters closed, a card
 * with a choice, the next chapter's silhouettes, the profile's line, the toast and the switch, in English, Russian and
 * German, at GUI scales 1 to 3 and on the smallest screen the game allows, 320×240, which is also what scale 4 gives a
 * 1280×960 window.
 *
 * <p>The state is set on the server and comes to the screen by the attachment's own sync, as in play.
 */
@SuppressWarnings("UnstableApiUsage")
public final class JournalGuiStand {

    /** The text column of the card on the smallest screen the game allows, 320×240, as the card lays it out. */
    private static final int NARROWEST_FIELD = 172;
    private static final int FIELD_LINES = 3;

    /** The items with the longest texts. */
    private static final List<String> LONG_CARDS = List.of("first_trade", "night_shift", "sulfur", "advanced_casing");

    private static final JournalState NEWCOMER = new JournalState(Set.of("guide_book"), Set.of());
    private static final JournalState MIDDLE = midway();
    private static final JournalState ALL = new JournalState(JournalManifest.ITEM_IDS, JournalManifest.CHAPTER_IDS);

    private JournalGuiStand() {
    }

    /** Two chapters closed with one optional item left behind, the third begun. */
    private static JournalState midway() {
        Set<String> items = new LinkedHashSet<>();
        JournalManifest.RECORD.items().forEach(item -> items.add(item.id()));
        JournalManifest.FIRST_CURRENT.items().forEach(item -> items.add(item.id()));
        items.remove("night_shift");
        items.addAll(List.of("ores", "circuit", "from_a_newer_build"));
        return new JournalState(items, Set.of("record", "first_current", "newer_chapter"));
    }

    public static void shoot(ClientGameTestContext context, TestSingleplayerContext world) {
        String english = probe(context);
        everyLocaleFits(context);
        grant(world, "ore_hunter");
        try {
            size(context, 1280, 720, 2);
            english(context, world);
            for (String locale : List.of("ru_ru", "de_de")) {
                switchLanguage(context, locale, english, false);
                ShotRecorder.locale(locale);
                translated(context, world, locale.substring(0, 2));
            }
        } finally {
            AlaClientConfig.showJournal = true;
            size(context, 1280, 720, 2);
            state(context, world, NEWCOMER);
            ShotRecorder.locale("en_us");
            switchLanguage(context, "en_us", english, true);
            context.runOnClient(mc -> mc.setScreenAndShow(null));
            context.waitTicks(3);
        }
    }

    private static void english(ClientGameTestContext context, TestSingleplayerContext world) {
        state(context, world, NEWCOMER);
        profile(context, "newcomer_profile_en_s2");
        journal(context, "newcomer_en_s2", screen -> { });
        journal(context, "next_chapter_en_s2", screen -> screen.journal().showChapter(JournalManifest.FIRST_CURRENT));
        state(context, world, MIDDLE);
        journal(context, "middle_en_s2", screen -> { });
        journal(context, "choice_en_s2", screen -> screen.journal().showItem(item("ores")));
        state(context, world, ALL);
        profile(context, "all_closed_profile_en_s2");
        journal(context, "all_closed_en_s2", screen -> { });
        toast(context, JournalManifest.FIRST_CURRENT, "toast_en_s2");

        AlaClientConfig.showJournal = false;
        profile(context, "hidden_en_s2");
        AlaClientConfig.showJournal = true;
        context.runOnClient(mc -> mc.setScreenAndShow(new AlaConfigScreen(null)));
        shot(context, "setting_en_s2");

        state(context, world, MIDDLE);
        size(context, 1280, 720, 1);
        journal(context, "middle_en_s1", screen -> { });
        size(context, 960, 720, 3);
        profile(context, "profile_en_small");
        journal(context, "middle_en_small", screen -> { });
        size(context, 1280, 720, 2);
    }

    private static void translated(ClientGameTestContext context, TestSingleplayerContext world, String locale) {
        state(context, world, MIDDLE);
        size(context, 1280, 720, 2);
        journal(context, "middle_" + locale + "_s2", screen -> { });
        size(context, 1280, 720, 3);
        profile(context, "profile_" + locale + "_s3");
        journal(context, "choice_" + locale + "_s3", screen -> screen.journal().showItem(item("ores")));
        toast(context, JournalManifest.MV, "toast_" + locale + "_s3");
        toast(context, JournalManifest.FIRST_CURRENT, "toast_first_current_" + locale + "_s3");
        size(context, 960, 720, 3);
        crowdedToast(context, "toast_crowded_" + locale + "_small");
        profile(context, "profile_" + locale + "_small");
        journal(context, "choice_" + locale + "_small", screen -> screen.journal().showItem(item("ores")));
        journal(context, "next_chapter_" + locale + "_small",
                screen -> screen.journal().showChapter(JournalManifest.RUBBER));
        state(context, world, ALL);
        journal(context, "all_closed_" + locale + "_small", screen -> { });
        for (String id : LONG_CARDS) {
            card(context, id, locale + "_small");
        }
        context.runOnClient(mc -> mc.setScreenAndShow(new AlaConfigScreen(null)));
        shot(context, "setting_" + locale + "_small");
        size(context, 1280, 720, 3);
        for (String id : LONG_CARDS) {
            card(context, id, locale + "_s3");
        }
        size(context, 1280, 720, 2);
    }

    private static JournalItem item(String id) {
        return JournalManifest.CHAPTERS.stream().flatMap(chapter -> chapter.items().stream())
                .filter(item -> item.id().equals(id)).findFirst().orElseThrow();
    }

    // ── One frame each ────────────────────────────────────────────────────────────────────────────

    private static void profile(ClientGameTestContext context, String name) {
        context.runOnClient(mc -> mc.setScreenAndShow(new DashboardScreen()));
        shot(context, name);
    }

    private static void journal(ClientGameTestContext context, String name, Consumer<DashboardScreen> before) {
        context.runOnClient(mc -> {
            DashboardScreen screen = new DashboardScreen();
            mc.setScreenAndShow(screen);
            screen.openJournalAtNextStep();
            before.accept(screen);
        });
        shot(context, name);
    }

    /** One item's card, and a failure when another card is open: the picture alone would not say which was asked. */
    private static void card(ClientGameTestContext context, String id, String suffix) {
        JournalItem wanted = item(id);
        journal(context, "card_" + id + "_" + suffix, screen -> {
            screen.journal().showChapter(JournalManifest.CHAPTERS.stream()
                    .filter(chapter -> chapter.items().contains(wanted)).findFirst().orElseThrow());
            screen.journal().showItem(wanted);
            if (screen.journal().item() != wanted) {
                throw new AssertionError("[MOD-1050] the card of " + id + " did not open");
            }
        });
    }

    private static void shot(ClientGameTestContext context, String name) {
        context.waitTicks(1);
        ShotRecorder.capture("gui_journal_" + name);
    }

    private static void toast(ClientGameTestContext context, JournalChapter chapter, String name) {
        context.runOnClient(mc -> {
            mc.setScreenAndShow(null);
            mc.gui.toastManager().clear();
            mc.gui.toastManager().addToast(new JournalToast(chapter));
        });
        context.waitTicks(30);   // the slide-in
        ShotRecorder.captureWithToasts("gui_journal_" + name);
        context.runOnClient(mc -> mc.gui.toastManager().clear());
    }

    /** Two of the game's own toasts first, so that ours sits at the height of the crosshair. */
    private static void crowdedToast(ClientGameTestContext context, String name) {
        context.runOnClient(mc -> {
            mc.setScreenAndShow(null);
            mc.gui.toastManager().clear();
            for (int i = 0; i < 2; i++) {
                mc.gui.toastManager().addToast(new SystemToast(new SystemToast.SystemToastId(),
                        Component.literal("Minecraft"), Component.literal("Vanilla toast")));
            }
            JournalChapter chapter = JournalManifest.FIRST_CURRENT;
            mc.gui.toastManager().addToast(new JournalToast(chapter));
        });
        context.waitTicks(30);
        ShotRecorder.captureWithToasts("gui_journal_" + name);
        context.runOnClient(mc -> mc.gui.toastManager().clear());
    }

    // ── The state and the window ──────────────────────────────────────────────────────────────────

    private static void state(ClientGameTestContext context, TestSingleplayerContext world, JournalState state) {
        world.getServer().runOnServer(server ->
                JournalStore.set(player(server.getPlayerList().getPlayers()), state));
        context.waitFor(mc -> known(JournalClientCache.current()).equals(known(state)));
    }

    /** What the client must end up with: ids this build does not know stay on the server. */
    private static JournalState known(JournalState state) {
        Set<String> items = new LinkedHashSet<>(state.items());
        items.retainAll(JournalManifest.ITEM_IDS);
        Set<String> chapters = new LinkedHashSet<>(state.chapters());
        chapters.retainAll(JournalManifest.CHAPTER_IDS);
        return new JournalState(items, chapters);
    }

    private static ServerPlayer player(List<ServerPlayer> players) {
        return players.getFirst();
    }

    private static void grant(TestSingleplayerContext world, String advancement) {
        world.getServer().runOnServer(server -> {
            AdvancementHolder holder = server.getAdvancements().get(Industrialization.id(advancement));
            ServerPlayer player = player(server.getPlayerList().getPlayers());
            holder.value().criteria().keySet().forEach(name -> player.getAdvancements().award(holder, name));
        });
    }

    private static void size(ClientGameTestContext context, int width, int height, int scale) {
        context.runOnClient(mc -> {
            mc.options.guiScale().set(scale);
            mc.getWindow().setWindowed(width, height);
        });
        context.waitTicks(3);
        context.runOnClient(mc -> {
            mc.getWindow().setGuiScale(mc.getWindow().calculateScale(scale, mc.isEnforceUnicode()));
            mc.resizeGui();
        });
        context.waitTicks(2);
        int[] gui = context.computeOnClient(mc -> new int[] {mc.getWindow().getGuiScaledWidth(),
                mc.getWindow().getGuiScaledHeight()});
        int wide = Math.ceilDiv(width, scale);
        if (gui[0] != wide || gui[1] != Math.ceilDiv(height, scale)) {
            throw new AssertionError("[MOD-1050] asked for a " + wide + "x" + Math.ceilDiv(height, scale)
                    + " screen, got " + gui[0] + "x" + gui[1]);
        }
    }

    // ── Every text, every locale ──────────────────────────────────────────────────────────────────

    /** No journal card of any locale is cut on the smallest screen: measured, not photographed. */
    private static void everyLocaleFits(ClientGameTestContext context) {
        List<String> cut = context.computeOnClient(mc -> {
            List<String> problems = new ArrayList<>();
            for (String locale : mc.getLanguageManager().getLanguages().keySet()) {
                JsonObject texts = texts(mc, locale);
                if (texts != null) {
                    toastProblems(mc, locale, texts, problems);
                }
                for (JournalChapter chapter : JournalManifest.CHAPTERS) {
                    for (JournalItem item : chapter.items()) {
                        List<String> keys = new ArrayList<>(List.of(item.doKey(), item.whyKey()));
                        if (item.hasWhere()) {
                            keys.add(item.whereKey());
                        }
                        for (String key : keys) {
                            if (texts != null && lines(mc, texts.get(key).getAsString(), NARROWEST_FIELD)
                                    > FIELD_LINES) {
                                problems.add(locale + " " + key);
                            }
                        }
                    }
                }
            }
            return problems;
        });
        if (!cut.isEmpty()) {
            throw new AssertionError("[MOD-1050] journal texts too long for a 320x240 screen or the toast: " + cut);
        }
    }

    /** Both lines of every chapter's toast. */
    private static void toastProblems(Minecraft mc, String locale, JsonObject texts, List<String> problems) {
        List<String> keys = new ArrayList<>(List.of(JournalToast.HEADER_KEY));
        JournalManifest.CHAPTERS.forEach(chapter -> keys.add(chapter.titleKey()));
        for (String key : keys) {
            if (lines(mc, texts.get(key).getAsString(), JournalToast.TEXT_WIDTH) > 1) {
                problems.add(locale + " toast: " + key);
            }
        }
    }

    private static int lines(Minecraft mc, String text, int field) {
        int width = PageText.wrapWidth(Component.literal(text), field);
        return GuideText.split(mc.font, text, (int) (width / PageText.MIN_SCALE)).size();
    }

    /** The mod's texts in a locale, or null for a language the mod does not ship. */
    private static JsonObject texts(Minecraft mc, String locale) {
        return mc.getResourceManager().getResource(Industrialization.id("lang/" + locale + ".json")).map(found -> {
            try (InputStreamReader reader = new InputStreamReader(found.open(), StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }).orElse(null);
    }

    // ── The language ──────────────────────────────────────────────────────────────────────────────

    private static String probe(ClientGameTestContext context) {
        return context.computeOnClient(mc -> Component.translatable("gui.alaindustrial.stats.title").getString());
    }

    /** As in {@code StatusLocaleGuiStands}: apply the language, then wait for its effect, bounded. */
    private static void switchLanguage(ClientGameTestContext context, String code, String english,
            boolean wantEnglish) {
        AtomicReference<CompletableFuture<Void>> reload = new AtomicReference<>();
        context.runOnClient(mc -> {
            mc.getLanguageManager().setSelected(code);
            mc.options.languageCode = code;
            reload.set(mc.reloadResourcePacks());
        });
        for (int i = 0; i < 100; i++) {
            if (reload.get().isDone() && english.equals(probe(context)) == wantEnglish) {
                context.waitTicks(2);
                return;
            }
            context.waitTicks(5);
        }
        throw new AssertionError("[MOD-1050] language switch to '" + code + "' did not land");
    }
}
