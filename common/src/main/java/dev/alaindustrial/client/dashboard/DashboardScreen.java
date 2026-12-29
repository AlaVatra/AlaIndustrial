package dev.alaindustrial.client.dashboard;

import com.mojang.blaze3d.platform.InputConstants;
import dev.alaindustrial.client.AlaClientConfig;
import dev.alaindustrial.client.screen.GuiStyle;
import dev.alaindustrial.client.screen.tabs.SideTabStrip;
import dev.alaindustrial.client.screen.tabs.TabPage;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * The player's "personal cabinet" (MOD-133) — an MMORPG-style profile screen, opened by the {@code K} hotkey or the
 * inventory corner button. The screen owns the panel, its header and the tab strip; the tabs are {@link ProfilePage}
 * (the career) and {@link JournalPage} (the Engineer's Journal, MOD-1050). With the journal switched off in the
 * client settings there is no strip and the screen is the profile alone.
 *
 * <p>{@link #isPauseScreen()} is {@code false} so the world keeps ticking (in singleplayer) while it
 * is open — otherwise the "live" numbers would freeze.
 */
public final class DashboardScreen extends Screen {
	static final int HEADER = 22;
	/** How much taller the panel is with the journal, so its "Next" line takes nothing from the modules. */
	static final int NEXT_LINE_ROOM = 16;
	private static final int PANEL_W = 384;
	private static final int PANEL_H = 248;
	/** What the tab strip needs left of the panel. */
	private static final int STRIP_ROOM = SideTabStrip.TAB_W - SideTabStrip.TAB_OVERLAP + 2;
	private static final int PROFILE = 0;
	private static final int JOURNAL = 1;

	private final SideTabStrip tabs = new SideTabStrip(0);
	private final JournalPage journal = new JournalPage(this);
	private final List<TabPage> pages;
	private int selected = PROFILE;
	private int panelX, panelY, panelW, panelH;

	public DashboardScreen() {
		super(Component.translatable("gui.alaindustrial.dashboard.title"));
		this.pages = AlaClientConfig.showJournal ? List.of(new ProfilePage(this), journal)
				: List.of(new ProfilePage(this));
	}

	@Override
	protected void init() {
		int left = showsJournal() ? STRIP_ROOM : 0;
		panelW = Math.min(this.width - Math.max(24, left + 6), PANEL_W);
		panelH = showsJournal() ? Math.min(this.height - 24, PANEL_H) + NEXT_LINE_ROOM
				: Math.min(this.height - 24, PANEL_H);
		panelX = Math.max(left, (this.width - panelW) / 2);
		panelY = (this.height - panelH) / 2;

		Component closeLabel = Component.translatable("gui.alaindustrial.dashboard.close");
		int closeW = this.font.width(closeLabel) + 12;
		addRenderableWidget(Button.builder(closeLabel, b -> this.onClose())
				.bounds(panelX + panelW - closeW - 6, panelY + 3, closeW, 16).build());
		pages.forEach(TabPage::init);
		showSelected();
	}

	@Override
	public void tick() {
		super.tick();
		pages.forEach(TabPage::tick);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		LocalPlayer player = Minecraft.getInstance().player;

		GuiStyle.panel(g, panelX, panelY, panelW, panelH);
		if (showsJournal()) {
			tabs.draw(g, panelX, panelY, pages, selected);
		}
		g.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + HEADER, GuiStyle.HEADER_BAR);
		g.fill(panelX + 1, panelY + HEADER, panelX + panelW - 1, panelY + HEADER + 1, GuiStyle.PANEL_LO);
		// On the first tab the header shows the player's name — this screen IS their profile.
		Component header = selected == PROFILE && player != null ? player.getName() : pages.get(selected).title();
		g.centeredText(this.font, header, panelX + panelW / 2, panelY + 7, GuiStyle.HEADER_TEXT);

		pages.get(selected).draw(g, mouseX, mouseY);
		int tab = tabAt(mouseX, mouseY);
		if (tab >= 0) {
			g.setTooltipForNextFrame(pages.get(tab).title(), mouseX, mouseY);
		} else {
			pages.get(selected).tooltip(g, mouseX, mouseY);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int tab = tabAt(event.x(), event.y());
			if (tab >= 0) {
				select(tab);
				clickSound();
				return true;
			}
			if (pages.get(selected).mouseClicked(event)) {
				clickSound();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		return pages.get(selected).mouseScrolled(mouseX, mouseY, scrollY)
				|| super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private void clickSound() {
		this.minecraft.getSoundManager()
				.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.25F));
	}

	private int tabAt(double mouseX, double mouseY) {
		return showsJournal() ? tabs.tabAt(mouseX, mouseY, panelX, panelY, pages.size()) : -1;
	}

	private void select(int tab) {
		selected = tab;
		showSelected();
	}

	private void showSelected() {
		for (int i = 0; i < pages.size(); i++) {
			pages.get(i).setShown(i == selected);
		}
	}

	/** Whether this screen has the journal: its tab and the "Next" line. */
	public boolean showsJournal() {
		return pages.size() > JOURNAL;
	}

	/** Whether the journal is the open tab. */
	public boolean onJournal() {
		return selected == JOURNAL;
	}

	/** The journal's page. */
	public JournalPage journal() {
		return journal;
	}

	/** Opens the journal at the nearest milestone; does nothing while the journal is switched off. */
	public void openJournalAtNextStep() {
		if (showsJournal()) {
			journal.showNextStep();
			select(JOURNAL);
		}
	}

	// --- What a page may use ------------------------------------------------------------------------

	int panelX() {
		return panelX;
	}

	int panelY() {
		return panelY;
	}

	int panelW() {
		return panelW;
	}

	int panelH() {
		return panelH;
	}

	/** Adds a widget of a page to the screen. */
	public <T extends GuiEventListener & Renderable & NarratableEntry> T addPageWidget(T widget) {
		return addRenderableWidget(widget);
	}
}
