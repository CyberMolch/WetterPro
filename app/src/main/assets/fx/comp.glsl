// Zusammensetzen: Himmel, Sonne, Sterne, Wolken, Landschaft, Regen, Blitz
uniform sampler2D clouds,ground,ground2; uniform float gmix; uniform vec2 cpx,res; uniform vec4 grade; /* Sättigung, Kontrast, Helligkeit, Sonnenstern */ uniform vec2 burst; uniform float stars,disc,rain,slant,flash,moon; uniform vec2 boltX;
float h21(vec2 p){vec3 a=fract(vec3(p.xyx)*.1031);a+=dot(a,a.yzx+33.33);return fract((a.x+a.y)*a.z);}
vec3 tm(vec3 x){x=max(x,0.)*.62;return pow((x*(2.51*x+.03))/(x*(2.43*x+.59)+.14),vec3(1./2.2));}
vec4 soft(vec2 u){vec4 c=texture(clouds,u)*.28;c+=texture(clouds,u+cpx*vec2(.8,.3))*.18;c+=texture(clouds,u+cpx*vec2(-.8,-.3))*.18;c+=texture(clouds,u+cpx*vec2(-.3,.8))*.18;c+=texture(clouds,u+cpx*vec2(.3,-.8))*.18;return vec4(c.rgb*c.rgb*4.,c.a);}
// Fallende Tropfen mit Bewegungsunschärfe in einer Tiefenebene; jede Spalte hat eigenes Tempo, Lücken und Helligkeit
float streaks(vec2 q,float k,float sp,float len,float w,float fill){q.x+=q.y*slant;float cx=q.x*k;float s=0.;for(int j=0;j<2;j++){float col=floor(cx+float(j)*.5);float r=h21(vec2(col,k+float(j)*9.));float v=sp*(.75+.5*r);float y=q.y/len*(.7+.6*r)-time*v+r*37.;float row=floor(y);float r2=h21(vec2(col*1.7+float(j),row+k));float fx=fract(cx+float(j)*.5)-(.25+.5*h21(vec2(row,col)));float fy=fract(y);s+=step(1.-fill,r2)*smoothstep(w,0.,abs(fx))*smoothstep(.0,.55,fy)*smoothstep(.62,.56,fy)*(.35+.65*fract(r2*7.));}return s;}
void main(){vec2 q=img();vec3 d=ray(q);vec4 c=soft(uv);float T=1.-c.a;vec3 s=sky(d);
 if(stars>0.){vec2 g=q*vec2(1080.,990.)/5.;vec2 i=floor(g);float r=h21(i);if(r>.982){vec2 f=fract(g)-.5-(vec2(h21(i+7.),h21(i+3.))-.5)*.6;float b=pow(h21(i+11.),3.)*1.1+.10;b*=.65+.35*sin(time*(.8+2.*r*h21(i+5.))+r*900.);s+=vec3(.85,.92,1.)*b*stars*exp(-dot(f,f)*34.)*smoothstep(.03,.25,d.y);}}
 float a=acos(clamp(dot(d,sunD),-1.,1.));s+=sunC*disc*smoothstep(.0150,.0115,a)*3.;
 float m=max(dot(d,sunD),0.);vec3 bl=sunC*sunI*(.16*pow(m,60.)+.05*pow(m,9.))*step(.01,disc);   // Lichthof auch vor den Wolken
 vec3 col=tm(s*T+c.rgb+bl+vec3(.55,.50,.95)*flash*(.07+c.a*(.16+c.b*1.7)));
 float l=dot(col,vec3(.3,.59,.11));col=clamp(l+(col-l)*grade.x,0.,1.);col=(col+(col*col*(3.-2.*col)-col)*(grade.y-1.)*2.6)*grade.z;
 vec2 gq=vec2(q.x,(q.y-1./3.)*1.5);vec4 gr=gq.y>0.?mix(texture(ground,gq),texture(ground2,gq),gmix):vec4(0.);col=col*(1.-gr.a)+gr.rgb*(1.+flash*1.2);
 if(grade.w>0.){vec2 e=(q-burst)*vec2(1080.,990.);float r=length(e)+1.,an=atan(e.y,e.x);float co=exp(-(r/13.)*(r/13.))*1.5;float gl=.5*exp(-r/60.)+.3*exp(-r/170.)+.1*exp(-r/420.);float w=.06*sin(time*.5);
  float st=pow(abs(cos(an*4.+.2+w)),90.)*exp(-r/(112.+14.*sin(time*.9)))*.75+pow(abs(cos(an*7.+.9-w)),60.)*exp(-r/75.)*.5;float vis=mix(.35,1.,T);float I=grade.w*(co+(gl+st*vis)*clamp(1.-e.y/150.,.25,1.));float k=clamp(co,0.,1.);
  col=1.-(1.-clamp(col,0.,1.))*(1.-clamp(I*(vec3(1.,.62,.26)*(1.-k)+vec3(1.,.93,.75)*k),0.,1.));}
 if(rain>0.){vec2 r=vec2(q.x,q.y*.9167);float v=.07*streaks(r,150.,7.5,.10,.16,.30+.3*rain)+.10*streaks(r+3.,78.,7.,.17,.10,.22+.22*rain)+.15*streaks(r+9.,34.,6.2,.30,.050,.10+.14*rain);
  float mist=texture(clouds,vec2(fract(q.x*.5+time*.01),.35)).a;col=mix(col,vec3(.30,.37,.47)*(.55+.2*mist),rain*(.10+.26*smoothstep(.40,.86,q.y)));col+=vec3(.75,.86,1.)*v*(.6+.4*rain);}
 if(flash>0.&&boltX.x>0.){float y=q.y;float x=boltX.x;float am=.05;float f=5.;for(int i=0;i<5;i++){float n=floor(y*f)+boltX.y*31.;x+=mix(h21(vec2(n,float(i)))-.5,h21(vec2(n+1.,float(i)))-.5,fract(y*f))*am;am*=.55;f*=2.1;}float dx=abs(q.x-x)*1080.;float k=smoothstep(.06,.12,y)*(1.-smoothstep(.70,.74,y))*(1.-gr.a);col+=(vec3(1.)*exp(-dx*.85)+vec3(.55,.45,1.)*exp(-dx*.050)*.36)*flash*1.6*k;}
 col+=(h21(gl_FragCoord.xy+fract(time)*61.)-.5)/255.;o=vec4(col,1.);}
