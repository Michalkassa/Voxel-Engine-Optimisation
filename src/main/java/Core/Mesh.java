package Core;

import static org.lwjgl.opengl.GL46.*;

public class Mesh {
    private int vao;
    private int vbo;
    private int ebo;
    private int vertexCount;

    private boolean indexed;

    public Mesh(float[] vertices, int[] indices){
        vertexCount = indices.length;
        indexed = true;

        ebo = glGenBuffers();
        vao = glGenVertexArrays();
        vbo = glGenBuffers();

        glBindVertexArray(vao);

        //VBO
        glBindBuffer(GL_ARRAY_BUFFER,vbo);
        glBufferData(GL_ARRAY_BUFFER,vertices,GL_STATIC_DRAW);

        //EBO
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices,GL_STATIC_DRAW);

        //vertex attribute layout
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 5 * Float.BYTES, 0L);
        glEnableVertexAttribArray(0);

        glVertexAttribPointer(1, 2, GL_FLOAT, false, 5 * Float.BYTES, 3 * Float.BYTES);
        glEnableVertexAttribArray(1);

        glBindVertexArray(0);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
    }

    public Mesh(float[] vertices, int vertexCount){
        this.vertexCount = vertexCount;

        indexed = false;

        vao = glGenVertexArrays();
        vbo = glGenBuffers();

        glBindVertexArray(vao);

        //VBO
        glBindBuffer(GL_ARRAY_BUFFER,vbo);
        glBufferData(GL_ARRAY_BUFFER,vertices,GL_STATIC_DRAW);

        //vertex attribute layout
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 5 * Float.BYTES, 0L);
        glEnableVertexAttribArray(0);

        glVertexAttribPointer(1, 2, GL_FLOAT, false, 5 * Float.BYTES, 3 * Float.BYTES);
        glEnableVertexAttribArray(1);

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
    }

    public void draw(){
        glBindVertexArray(vao);
        if(indexed) {
            glDrawElements(GL_TRIANGLES, vertexCount, GL_UNSIGNED_INT, 0);
        }else{
            glDrawArrays(GL_TRIANGLES, 0, vertexCount);
        }
    }

    public void cleanup(){
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);
        glDeleteBuffers(ebo);
    }
}
