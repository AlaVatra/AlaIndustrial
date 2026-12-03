package dev.alaindustrial.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** The door's plate sprite is exactly the solid texels of its top tile (MOD-1037), or the two passes drift apart. */
class ReactorDoorPlateTextureTest {

	@Test
	void thePlateIsTheTopTileWithoutItsSlit() throws IOException {
		BufferedImage top = texture("reactor_door_top");
		BufferedImage plate = texture("reactor_door_top_plate");
		for (int y = 0; y < top.getHeight(); y++) {
			for (int x = 0; x < top.getWidth(); x++) {
				int argb = top.getRGB(x, y);
				int expected = argb >>> 24 == 255 ? argb : 0;
				assertEquals(expected, plate.getRGB(x, y), "texel " + x + ", " + y);
			}
		}
	}

	private static BufferedImage texture(String name) throws IOException {
		try (InputStream in = ReactorDoorPlateTextureTest.class
				.getResourceAsStream("/assets/alaindustrial/textures/block/" + name + ".png")) {
			return ImageIO.read(in);
		}
	}
}
