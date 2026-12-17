#version 300 es
out vec2 uv;
void main(){vec2 p=vec2(float((gl_VertexID&1)<<2)-1.,float((gl_VertexID&2)<<1)-1.);uv=p*.5+.5;gl_Position=vec4(p,0.,1.);}
