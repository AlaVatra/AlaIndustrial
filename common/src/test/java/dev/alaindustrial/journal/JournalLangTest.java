package dev.alaindustrial.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Every journal text exists in every locale, and no journal key is left without an owner (MOD-1054). */
class JournalLangTest {

	private static final Path LANG = Path.of("src/main/resources/assets/alaindustrial/lang");
	private static final String PREFIX = "journal.alaindustrial.";

	@Test
	void everyLocaleHasExactlyTheTextsOfTheJournal() throws IOException {
		List<Path> files;
		try (Stream<Path> listed = Files.list(LANG)) {
			files = listed.filter(file -> file.toString().endsWith(".json")).sorted().toList();
		}
		assertTrue(files.size() > 1, "no locales in " + LANG.toAbsolutePath());
		List<String> problems = new ArrayList<>();
		for (Path file : files) {
			problems(texts(file)).forEach(problem -> problems.add(file.getFileName() + ": " + problem));
		}
		assertEquals(List.of(), problems);
	}

	@Test
	void aPlantedMistakeIsNamed() throws IOException {
		Map<String, String> texts = texts(LANG.resolve("en_us.json"));
		String missing = JournalManifest.MV.items().getFirst().whyKey();
		texts.remove(missing);
		texts.put(PREFIX + "mv.no_such_item.do", "Nobody shows this.");
		assertEquals(List.of("no text " + missing, "nobody shows " + PREFIX + "mv.no_such_item.do"), problems(texts));
	}

	private static List<String> problems(Map<String, String> texts) {
		TreeSet<String> wanted = new TreeSet<>(List.of(JournalManifest.CHAPTERS.getLast().nextKey()));
		for (JournalChapter chapter : JournalManifest.CHAPTERS) {
			wanted.addAll(List.of(chapter.titleKey(), chapter.goalKey()));
			if (chapter.reward().titleKey() != null) {
				wanted.add(chapter.reward().titleKey());
			}
			for (JournalItem item : chapter.items()) {
				wanted.addAll(List.of(item.titleKey(), item.doKey(), item.whyKey()));
				if (item.hasWhere()) {
					wanted.add(item.whereKey());
				}
			}
		}
		List<String> problems = new ArrayList<>();
		wanted.stream().filter(key -> texts.getOrDefault(key, "").isBlank())
				.forEach(key -> problems.add("no text " + key));
		texts.keySet().stream().filter(key -> key.startsWith(PREFIX) && !wanted.contains(key)).sorted()
				.forEach(key -> problems.add("nobody shows " + key));
		return problems;
	}

	private static Map<String, String> texts(Path file) throws IOException {
		JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
		Map<String, String> texts = new HashMap<>();
		json.entrySet().forEach(entry -> texts.put(entry.getKey(), entry.getValue().getAsString()));
		return texts;
	}
}
