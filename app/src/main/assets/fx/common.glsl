#version 300 es
precision highp float;
precision highp sampler3D;
precision highp sampler2D;
in vec2 uv; out vec4 o;
// Bildausschnitt: Bildpunkt der Landschaft (0..1, y nach unten) = crop.xy + uv * crop.zw
uniform vec4 crop;
uniform float time;
uniform vec3 top,mid,hor,sunC,lit,shade,sunD; uniform float sunI;
uniform float horizon;   // Horizont der Wolkenschicht im Landschaftsbild
#define HZ horizon
vec2 img(){return crop.xy+vec2(uv.x,1.-uv.y)*crop.zw;}
vec3 ray(vec2 q){return normalize(vec3((q.x-.5)/1.10,(HZ-q.y)*.91667/1.10,1.));}
vec3 sky(vec3 d){float e=max(d.y,0.);vec3 c=mix(hor,mid,smoothstep(0.,.22,e));c=mix(c,top,smoothstep(.12,.62,e));float m=max(dot(d,sunD),0.);
 return c+sunC*sunI*(.55*pow(m,6.)*exp(-e*5.5)+.34*pow(m,70.)+pow(m,700.)+.16*pow(m,14.));}
