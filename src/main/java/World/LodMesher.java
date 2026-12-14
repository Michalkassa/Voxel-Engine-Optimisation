package World;

import java.util.Arrays;

public final class LodMesher {

    private static final int COLUMNS = Chunk.CHUNK_SIZE;

    private LodMesher() {
    }

    // Builds a packed mesh of 16 x 16 columns, each voxel scale blocks wide, straight from the generator.
    // Positions are in voxels relative to the node's first chunk.
    public static int[] buildVertexData(LodNode node, TerrainGenerator generator) {
        int scale = node.voxelScale();
        int originX = node.minChunkX() * Chunk.CHUNK_SIZE;
        int originZ = node.minChunkZ() * Chunk.CHUNK_SIZE;

        int[][] heights = new int[COLUMNS + 2][COLUMNS + 2];
        for (int i = 0; i < COLUMNS + 2; i++) {
            for (int k = 0; k < COLUMNS + 2; k++) {
                int worldX = originX + (i - 1) * scale + scale / 2;
                int worldZ = originZ + (k - 1) * scale + scale / 2;
                heights[i][k] = generator.getHeight(worldX, worldZ);
            }
        }

        // Column tops in voxels including water, with a ring of neighbouring columns around the region
        int[][] tops = new int[COLUMNS + 2][COLUMNS + 2];
        for (int i = 0; i < COLUMNS + 2; i++) {
            for (int k = 0; k < COLUMNS + 2; k++) {
                tops[i][k] = voxelHeight(generator.surfaceHeight(heights[i][k]), scale);
            }
        }
        // A voxel is solid when it is below its column's top. Ambient occlusion only samples one column out.
        BlockFaces.Solidity solidity = (vi, vy, vk) -> vy < 0 || vy < tops[vi + 1][vk + 1];
        int[] ao = new int[4];

        int[] buffer = new int[COLUMNS * COLUMNS * 24];
        int count = 0;

        for (int i = 0; i < COLUMNS; i++) {
            for (int k = 0; k < COLUMNS; k++) {
                int height = heights[i + 1][k + 1];
                int slope = Math.max(
                        Math.abs(heights[i + 2][k + 1] - heights[i][k + 1]),
                        Math.abs(heights[i + 1][k + 2] - heights[i + 1][k])) / scale;
                TerrainGenerator.Column column = generator.describeColumn(
                        originX + i * scale + scale / 2, originZ + k * scale + scale / 2, height, slope);
                int top = tops[i + 1][k + 1];

                if (count + 4 > buffer.length) buffer = Arrays.copyOf(buffer, buffer.length * 2);
                BlockFaces.faceAmbientOcclusion(0, i, top - 1, k, solidity, ao);
                count = BlockFaces.emitFace(buffer, count, 0, blockAt(column, top, top - 1, scale), i, top - 1, k, ao);

                for (int face = 2; face < BlockFaces.FACE_COUNT; face++) {
                    int[] normal = BlockFaces.FACE_NORMALS[face];
                    int ni = i + normal[0];
                    int nk = k + normal[2];
                    int neighbourTop = tops[ni + 1][nk + 1];
                    boolean border = ni < 0 || ni >= COLUMNS || nk < 0 || nk >= COLUMNS;
                    // A one voxel skirt at region edges covers gaps against neighbours at other detail levels
                    int exposedFrom = border ? Math.max(0, neighbourTop - 1) : neighbourTop;

                    for (int vy = exposedFrom; vy < top; vy++) {
                        if (count + 4 > buffer.length) buffer = Arrays.copyOf(buffer, buffer.length * 2);
                        BlockFaces.faceAmbientOcclusion(face, i, vy, k, solidity, ao);
                        count = BlockFaces.emitFace(buffer, count, face, blockAt(column, top, vy, scale), i, vy, k, ao);
                    }
                }
            }
        }
        return Arrays.copyOf(buffer, count);
    }

    // Rounds down so coarse terrain sits at or below the finer, nearer terrain next to it: the step at an LOD
    // boundary then faces away from the player and is hidden by the nearer terrain
    public static int voxelHeight(int heightInBlocks, int scale) {
        return Math.max(1, Math.floorDiv(heightInBlocks - gridBase(scale), scale));
    }

    // World height of the bottom of voxel 0. The grid starts at or just below y = 0 so that sea level is always
    // a voxel boundary, and water sits at sea level at every detail level.
    public static int gridBase(int scale) {
        int remainder = Math.floorMod(TerrainGenerator.SEA_LEVEL, scale);
        return remainder == 0 ? 0 : remainder - scale;
    }

    private static int blockAt(TerrainGenerator.Column column, int top, int voxelY, int scale) {
        return column.blockAtDepth((top - 1 - voxelY) * scale).ordinal();
    }
}
