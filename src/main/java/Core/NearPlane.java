package Core;

import World.Chunk;

// How far in front of the camera the near clipping plane can sit. Depth precision depends mostly on the near plane,
// so when the camera is high above the world it is pushed out as far as it can go without cutting into terrain.
public final class NearPlane {

    // Used near the ground, where blocks can be right in front of the camera
    private static final float MIN_DISTANCE = 0.1f;
    // No terrain reaches above the top of a chunk
    private static final float TERRAIN_TOP = Chunk.CHUNK_HEIGHT;
    // Leaves a little room so rounding never lets the plane reach the terrain
    private static final float SAFETY_MARGIN = 0.9f;

    private NearPlane() {
    }

    public static float distance(float cameraY, float fovRadians, float aspectRatio) {
        float heightAboveTerrain = cameraY - TERRAIN_TOP;
        return Math.max(MIN_DISTANCE, heightAboveTerrain * cornerDepthRatio(fovRadians, aspectRatio) * SAFETY_MARGIN);
    }

    // Terrain is at least heightAboveTerrain away in every direction, but the near plane is measured along the view
    // direction. Towards the screen corners, the directions furthest off it, a point that far away is only this
    // fraction of it deep.
    private static float cornerDepthRatio(float fovRadians, float aspectRatio) {
        double tanY = Math.tan(fovRadians / 2.0);
        double tanX = tanY * aspectRatio;
        return (float) (1.0 / Math.sqrt(1.0 + tanX * tanX + tanY * tanY));
    }
}
