package Core;

import static org.lwjgl.glfw.GLFW.*;


public class Window {

    private static long windowId;
    private final int width;
    private final int height;
    private final String title;

    public Window(int width, int height, String title){
        this.width = width;
        this.height = height;
        this.title = title;
    }

    public void create() {
        if (!glfwInit()) {
            throw new RuntimeException("GLFW unable to initialize");
        }
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);

        windowId = glfwCreateWindow(width, height, title, 0, 0);

        glfwSetInputMode(windowId, GLFW_CURSOR, GLFW_CURSOR_DISABLED);
    }

    public void update(){

    }

    public boolean ShouldClose(){
        return glfwWindowShouldClose(windowId);
    }


    public void cleanup(){
        glfwDestroyWindow(windowId);
        glfwTerminate();
    }

    public long getWindowId(){
        return windowId;
    }


}

