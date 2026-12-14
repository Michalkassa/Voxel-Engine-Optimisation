package Core;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import World.Chunk;

import static org.junit.jupiter.api.Assertions.*;

class NearPlaneTest {

    private static final float GROUND_NEAR_PLANE = 0.1f;
    private static final float TERRAIN_TOP = Chunk.CHUNK_HEIGHT;

    private static final float DEFAULT_FOV = (float) Math.toRadians(80f);
    private static final float ZOOM_FOV = (float) Math.toRadians(20f);
    private static final float WIDE_ASPECT = 16f / 9f;

    @Test
    void staysAtTheGroundValueWhenTheCameraIsAmongTheTerrain() {
        assertEquals(GROUND_NEAR_PLANE, NearPlane.distance(70f, DEFAULT_FOV, WIDE_ASPECT), 1e-6f);
    }

    @Test
    void staysAtTheGroundValueJustAboveTheHighestTerrain() {
        assertEquals(GROUND_NEAR_PLANE, NearPlane.distance(TERRAIN_TOP + 0.05f, DEFAULT_FOV, WIDE_ASPECT), 1e-6f);
    }

    @Test
    void growsTheHigherTheCameraIsAboveTheTerrain() {
        float lower = NearPlane.distance(TERRAIN_TOP + 5_000f, DEFAULT_FOV, WIDE_ASPECT);
        float higher = NearPlane.distance(TERRAIN_TOP + 10_000f, DEFAULT_FOV, WIDE_ASPECT);

        assertTrue(lower > GROUND_NEAR_PLANE);
        assertTrue(higher > lower);
    }

    @Test
    void highUpTheNearPlaneIsALargeShareOfTheHeight() {
        float height = 10_000f;

        float near = NearPlane.distance(TERRAIN_TOP + height, DEFAULT_FOV, WIDE_ASPECT);

        assertTrue(near >= 0.25f * height, "near plane " + near + " is too small to help depth precision");
    }

    @Test
    void neverCutsIntoTheHighestPossibleTerrainAnywhereOnScreen() {
        float[] fovs = {DEFAULT_FOV, ZOOM_FOV};
        float[] aspects = {WIDE_ASPECT, 1f};
        float[] heights = {0.5f, 10f, 1_000f, 100_000f};

        for (float fov : fovs) {
            for (float aspect : aspects) {
                for (float height : heights) {
                    float cameraY = TERRAIN_TOP + height;
                    float near = NearPlane.distance(cameraY, fov, aspect);
                    for (int pitch = -89; pitch <= 89; pitch += 1) {
                        assertTerrainTopNotClipped(cameraY, near, fov, aspect, pitch);
                    }
                }
            }
        }
    }

    // Casts a ray through a grid of screen points, corners included, and checks that where each ray meets the
    // top of the world it is no closer to the camera than the near plane
    private static void assertTerrainTopNotClipped(float cameraY, float near, float fov, float aspect, int pitchDegrees) {
        float pitch = (float) Math.toRadians(pitchDegrees);
        Vector3f eye = new Vector3f(0f, cameraY, 0f);
        Vector3f forward = new Vector3f((float) Math.cos(pitch), (float) Math.sin(pitch), 0f);
        Matrix4f viewToWorld = new Matrix4f().setLookAt(eye, new Vector3f(eye).add(forward), new Vector3f(0f, 1f, 0f)).invert();

        float tanY = (float) Math.tan(fov / 2f);
        float tanX = tanY * aspect;
        int steps = 8;
        for (int i = 0; i <= steps; i++) {
            for (int j = 0; j <= steps; j++) {
                float ndcX = -1f + 2f * i / steps;
                float ndcY = -1f + 2f * j / steps;
                // In view space this ray moves one unit of depth for every unit along it
                Vector3f ray = viewToWorld.transformDirection(new Vector3f(ndcX * tanX, ndcY * tanY, -1f));
                if (ray.y >= 0f) continue;

                float depth = (TERRAIN_TOP - cameraY) / ray.y;
                assertTrue(depth >= near, String.format(
                        "terrain top clipped: depth %.4f < near %.4f (fov %.1f, aspect %.2f, height %.1f, pitch %d)",
                        depth, near, Math.toDegrees(fov), aspect, cameraY - TERRAIN_TOP, pitchDegrees));
            }
        }
    }
}
