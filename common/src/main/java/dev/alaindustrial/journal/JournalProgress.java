package dev.alaindustrial.journal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The saved and synced form of one player's {@link JournalState} (MOD-1049): the {@code player_journal} attachment.
 *
 * <p>On disk both lists are kept whole, ids this build does not know included, so a world that visited an older build
 * loses nothing. The packet to the owner carries only ids the manifest knows: the client can show no others, and a
 * strange save can never outgrow the packet's caps.
 */
public record JournalProgress(JournalState state) {

	/** The value of a player who has no journal data yet. */
	public static final JournalProgress EMPTY = new JournalProgress(JournalState.EMPTY);

	/** Map-codec form; drives both {@link #CODEC} (Fabric) and NeoForge's {@code serialize}. */
	public static final MapCodec<JournalProgress> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.STRING.listOf().optionalFieldOf("items", List.of())
					.forGetter(progress -> List.copyOf(progress.state().items())),
			Codec.STRING.listOf().optionalFieldOf("chapters", List.of())
					.forGetter(progress -> List.copyOf(progress.state().chapters())))
			.apply(instance, JournalProgress::of));

	public static final Codec<JournalProgress> CODEC = MAP_CODEC.codec();

	private static final int MAX_ID_LENGTH = 64;
	private static final int MAX_IDS = 256;

	private static final StreamCodec<io.netty.buffer.ByteBuf, List<String>> IDS =
			ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).apply(ByteBufCodecs.list(MAX_IDS));

	public static final StreamCodec<RegistryFriendlyByteBuf, JournalProgress> STREAM_CODEC = StreamCodec.of(
			(buffer, value) -> {
				IDS.encode(buffer, known(value.state().items(), JournalManifest.ITEM_IDS));
				IDS.encode(buffer, known(value.state().chapters(), JournalManifest.CHAPTER_IDS));
			},
			buffer -> of(IDS.decode(buffer), IDS.decode(buffer)));

	public JournalProgress {
		state = state == null ? JournalState.EMPTY : state;
	}

	private static JournalProgress of(List<String> items, List<String> chapters) {
		return items.isEmpty() && chapters.isEmpty() ? EMPTY
				: new JournalProgress(new JournalState(new LinkedHashSet<>(items), new LinkedHashSet<>(chapters)));
	}

	private static List<String> known(Collection<String> ids, Set<String> manifest) {
		return ids.stream().filter(manifest::contains).toList();
	}
}
