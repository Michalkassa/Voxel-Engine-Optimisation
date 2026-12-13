package World;

// One 16x16x16 cube of blocks inside a Chunk column.
// The block array only exists while the section holds at least one non-air block, so the empty sky
// that makes up most of a column costs no memory. Removing the last block frees the array again.
final class ChunkSection {

    static final int VOLUME = Chunk.CHUNK_SIZE * Chunk.SECTION_HEIGHT * Chunk.CHUNK_SIZE;
    private static final byte AIR = (byte) Block.AIR.ordinal();

    // null while the section is all air
    private byte[] blocks;
    // How many blocks are not air, so we know when the array can be dropped
    private int nonAirCount;

    // x and z use 4 bits each and y the bits above them, so one section is a flat array of 4096 bytes
    static int index(int x, int y, int z) {
        return (y << 8) | (z << 4) | x;
    }

    // Coordinates are local to the section (0-15). Chunk checks the bounds before calling in.
    byte getBlock(int x, int y, int z) {
        return blockAtIndex(index(x, y, z));
    }

    // Lets the mesher walk the section as a flat array; x = i & 15, z = (i >> 4) & 15, y = i >> 8
    byte blockAtIndex(int i) {
        return blocks == null ? AIR : blocks[i];
    }

    void setBlock(int x, int y, int z, byte block) {
        if (blocks == null) {
            if (block == AIR) return;
            blocks = new byte[VOLUME];
        }

        int i = index(x, y, z);
        byte old = blocks[i];
        if (old == block) return;

        if (old == AIR) nonAirCount++;
        if (block == AIR) nonAirCount--;
        blocks[i] = block;

        if (nonAirCount == 0) blocks = null;
    }

    boolean isEmpty() {
        return blocks == null;
    }
}
