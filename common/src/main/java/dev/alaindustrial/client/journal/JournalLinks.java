package dev.alaindustrial.client.journal;

import dev.alaindustrial.client.blueprint.BlueprintCatalog;
import dev.alaindustrial.client.blueprint.BlueprintInput;
import dev.alaindustrial.client.guide.GuideBookClientAccess;
import dev.alaindustrial.journal.JournalItem;
import net.minecraft.client.gui.screens.Screen;

/**
 * From a card of the Engineer's Journal to the "how" (MOD-1051): the guide book's page and the blueprint. Both return
 * to {@code parent} when closed.
 */
public final class JournalLinks {

	private JournalLinks() {
	}

	public static void openGuide(JournalItem item, Screen parent) {
		GuideBookClientAccess.openAt(item.guide().tab(), item.guide().entry(), parent);
	}

	public static boolean hasBlueprint(JournalItem item) {
		return item.blueprint() != null && BlueprintCatalog.byId(item.blueprint()).isPresent();
	}

	/** Does nothing for an item with no blueprint. */
	public static void openBlueprint(JournalItem item, Screen parent) {
		if (item.blueprint() != null) {
			BlueprintCatalog.byId(item.blueprint()).ifPresent(def -> BlueprintInput.open(def, parent));
		}
	}
}
