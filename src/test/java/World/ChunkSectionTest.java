package World;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChunkSectionTest {

    private static final byte AIR = (byte) Block.AIR.ordinal();
    private static final byte STONE = (byte) Block.STONE.ordinal();
    private static final byte DIRT = (byte) Block.DIRT.ordinal();

    private ChunkSection section;

    @BeforeEach
    void setUp() {
        section = new ChunkSection();
    }

    @Test
    void newSectionIsEmptyAndReadsAir() {
        assertTrue(section.isEmpty());
        assertEquals(AIR, section.getBlock(0, 0, 0));
        assertEquals(AIR, section.getBlock(15, 15, 15));
    }

    @Test
    void settingABlockAllocatesTheSectionAndStoresIt() {
        section.setBlock(3, 7, 12, STONE);

        assertFalse(section.isEmpty());
        assertEquals(STONE, section.getBlock(3, 7, 12));
        assertEquals(AIR, section.getBlock(12, 7, 3));
    }

    @Test
    void settingAirInAnEmptySectionKeepsItEmpty() {
        section.setBlock(1, 1, 1, AIR);

        assertTrue(section.isEmpty());
    }

    @Test
    void removingTheLastBlockFreesTheSection() {
        section.setBlock(0, 0, 0, STONE);
        section.setBlock(15, 15, 15, DIRT);

        section.setBlock(0, 0, 0, AIR);
        assertFalse(section.isEmpty());

        section.setBlock(15, 15, 15, AIR);
        assertTrue(section.isEmpty());
        assertEquals(AIR, section.getBlock(15, 15, 15));
    }

    @Test
    void replacingABlockDoesNotChangeTheBlockCount() {
        section.setBlock(4, 4, 4, STONE);
        section.setBlock(4, 4, 4, DIRT);

        assertEquals(DIRT, section.getBlock(4, 4, 4));

        section.setBlock(4, 4, 4, AIR);
        assertTrue(section.isEmpty());
    }

    @Test
    void settingTheSameBlockTwiceCountsItOnce() {
        section.setBlock(2, 9, 5, STONE);
        section.setBlock(2, 9, 5, STONE);

        section.setBlock(2, 9, 5, AIR);

        assertTrue(section.isEmpty());
    }

    @Test
    void sectionCanBeFilledAgainAfterBeingFreed() {
        section.setBlock(6, 6, 6, STONE);
        section.setBlock(6, 6, 6, AIR);

        section.setBlock(6, 6, 6, DIRT);

        assertFalse(section.isEmpty());
        assertEquals(DIRT, section.getBlock(6, 6, 6));
    }

    @Test
    void everyPositionInTheSectionIsStoredSeparately() {
        for (int y = 0; y < Chunk.SECTION_HEIGHT; y++) {
            for (int z = 0; z < Chunk.CHUNK_SIZE; z++) {
                for (int x = 0; x < Chunk.CHUNK_SIZE; x++) {
                    section.setBlock(x, y, z, (byte) (1 + (x + y + z) % 3));
                }
            }
        }

        for (int y = 0; y < Chunk.SECTION_HEIGHT; y++) {
            for (int z = 0; z < Chunk.CHUNK_SIZE; z++) {
                for (int x = 0; x < Chunk.CHUNK_SIZE; x++) {
                    assertEquals((byte) (1 + (x + y + z) % 3), section.getBlock(x, y, z));
                }
            }
        }
    }
}
