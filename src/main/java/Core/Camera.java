package Core;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3i;

public class Camera {

    public Vector3f position;
    public Vector3f target;

    private float cameraYaw = 0.0f;
    private float cameraPitch = 0.0f;
    private float fov;
    private Raycast raycast;
    private static final float INTERACTION_DISTANCE = 4f;

    //TODO fix to private
    public Vector3f direction;
    public Vector3f up;
    public Vector3f right;

    private final static Vector3f WORLD_UP = new Vector3f(0,1,0);


    public Camera(Vector3f positon, Vector3f target, float fov){
        this.position = positon;
        this.target = target;
        this.fov = fov;
        this.direction = new Vector3f();
        this.up = new Vector3f();
        this.right = new Vector3f();
    }

    public Vector3i shootRaycast(){
        raycast.setDirection(direction);
        raycast.setOrigin(position);
        return raycast.getBlockPosition();
    }

    public Vector3i shootPlacementRaycast(){
        raycast.setDirection(direction);
        raycast.setOrigin(position);
        return raycast.getPlacementPosition();
    }

    private void setDirection(float dt){

        if (cameraPitch > 89) cameraPitch = 89;
        if (cameraPitch < -89) cameraPitch = -89;


        float limit = (float) Math.toRadians(89.0f);
        if (cameraPitch > limit) cameraPitch = limit;
        if (cameraPitch < -limit) cameraPitch = -limit;


        direction.x = (float) (Math.cos(cameraPitch) * Math.cos(cameraYaw));
        direction.y = (float) (Math.sin(cameraPitch));
        direction.z = (float) (Math.cos(cameraPitch) * Math.sin(cameraYaw));


        direction.normalize();
    }

    public void update(float dt){
        //movement(dt);
        setDirection(dt);
        right.set(direction).cross(WORLD_UP).normalize();
        up.set(right).cross(direction).normalize();
    }

    public Matrix4f getViewMatrix(Matrix4f dest) {
        return dest.setLookAt(
                position,
                new Vector3f(position).add(direction),
                up
        );
    }

    public float getFOV() {
        return fov;
    }

    public void setPosition(Vector3f position) {
        this.position = position;
    }

    public void setYaw(float yaw) {
        cameraYaw = yaw;
    }

    public void setPitch(float pitch) {
       cameraPitch = pitch;
    }

    public void setRaycast(Raycast raycast) {
        this.raycast = raycast;
    }

    public void setFOV(float fov){
        this.fov = fov;
    }
}
