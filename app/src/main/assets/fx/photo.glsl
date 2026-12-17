// Startseite: geliefertes Landschaftsfoto als Grundlage, davor dieselben Live-Wolken, Regen, Blitze und Lichter wie bisher
uniform sampler2D photo,photo2,mask,mask2;
uniform vec4 pr2;      // Lage des zweiten Fotos
uniform vec4 pr;       // Lage des Fotos in der Fläche: links, oben, Breite, Höhe (0..1, y nach unten)
uniform vec2 has;      // 1 = Foto vorhanden, 0 = neutraler dunkelblauer Verlauf
uniform vec2 nt;       // Nachtbehandlung je Foto
uniform float nc;      // Nachtbehandlung der Wolken
uniform vec4 mood;     // Farbstimmung der Wetterlage, w = Nebel
uniform vec4 twi;      // Dämmerung: Farbe und Stärke
uniform float dusk;    // Abdunkelung zwischen Tag und Nacht
uniform vec2 lamp;     // Lichtquelle hinter der Wetterillustration
uniform float hz;      // Horizont in der Fläche
vec3 cub(sampler2D t,vec2 u){vec2 R=vec2(768.,340.),p=u*R-.5,f=fract(p);p=floor(p);vec2 f2=f*f,f3=f2*f;
 vec2 w0=-.5*f3+f2-.5*f,w1=1.5*f3-2.5*f2+1.,w2=-1.5*f3+2.*f2+.5*f,w3=.5*f3-.5*f2;vec2 w=w1+w2,a=(p-.5)/R,b=(p+.5+w2/w)/R,c=(p+2.5)/R;
 vec3 r=texture(t,vec2(b.x,a.y)).rgb*w.x*w0.y+(texture(t,vec2(a.x,b.y)).rgb*w0.x+texture(t,b).rgb*w.x+texture(t,vec2(c.x,b.y)).rgb*w3.x)*w.y+texture(t,vec2(b.x,c.y)).rgb*w.x*w3.y;
 return max(r/(w.x*w0.y+(w0.x+w.x+w3.x)*w.y+w.x*w3.y),0.);}
vec3 nacht(vec3 c,float k){float l=dot(c,vec3(.3,.59,.11));return mix(c,mix(vec3(l),c,.42)*vec3(.34,.42,.64),k);}
vec3 bild(sampler2D t,vec2 u,float h,float n,float y){vec3 c=mix(vec3(.012,.042,.115),vec3(.045,.115,.235),smoothstep(0.,1.,y));if(h<=0.)return c;
 if(u.y<0.)u.y=min(-u.y*.85,.46);else if(u.y>.989)u.y=1.978-u.y;u.y=max(u.y,.0103);   // Himmel nach oben weich fortgesetzt
 return mix(c,nacht(cub(t,u),n),h);}
float boden(sampler2D t,vec2 u){return u.y<0.?0.:texture(t,vec2(u.x,min(u.y,1.))).r;}
void main(){vec2 q=img();vec2 v=vec2(uv.x,1.-uv.y);vec2 u=(v-pr.xy)/pr.zw,u2=(v-pr2.xy)/pr2.zw;vec3 d=ray(q);vec4 c=soft(uv);
 vec3 P=mix(bild(photo,u,has.x,nt.x,v.y),bild(photo2,u2,has.y,nt.y,v.y),gmix);float M=mix(boden(mask,u)*has.x,boden(mask2,u2)*has.y,gmix);
 P*=mix(mood.rgb,vec3(1.),.6*mix(nt.x,nt.y,gmix))*(1.-.50*dusk);float g=dot(P,vec3(.3,.59,.11));P=mix(P,vec3(.50,.56,.64)*(.55+.45*g),mood.a*smoothstep(-.10,.75,v.y/hz)*.62);
 float st0=0.;if(stars>0.){vec2 e=q*vec2(1080.,990.)/5.;vec2 i=floor(e);float r=h21(i);if(r>.982){vec2 f=fract(e)-.5-(vec2(h21(i+7.),h21(i+3.))-.5)*.6;float b=pow(h21(i+11.),3.)*1.1+.10;b*=.65+.35*sin(time*(.8+2.*r*h21(i+5.))+r*900.);st0=b*stars*exp(-dot(f,f)*34.)*smoothstep(.03,.25,d.y);}}
 // Wolken in derselben Beleuchtung und Farbgebung wie bisher
 vec3 cc=tm(c.rgb/max(c.a,.03)+vec3(.55,.50,.95)*flash*(.16+c.b*1.7));float l=dot(cc,vec3(.3,.59,.11));cc=clamp(l+(cc-l)*grade.x,0.,1.);cc=(cc+(cc*cc*(3.-2.*cc)-cc)*(grade.y-1.)*2.6)*grade.z;cc=nacht(cc,nc)*(1.-.35*dusk);
 vec3 S=P+vec3(.85,.92,1.)*st0*.8+vec3(.55,.50,.95)*flash*.05;
 // Dämmerung: warmer Verlauf über dem Horizont
 float w=twi.w*exp(-max(hz-v.y,0.)/.17);S=1.-(1.-clamp(S,0.,1.))*(1.-twi.rgb*w);cc=1.-(1.-clamp(cc,0.,1.))*(1.-twi.rgb*w*.55);
 vec3 col=mix(S,cc,c.a);
 // Sonnen- bzw. Mondlicht und Strahlen gehen von der Illustration aus; kein zweiter Himmelskörper
 vec2 e=(v-lamp)*vec2(1.,res.y/res.x)*1080.;float r=length(e)+1.,an=atan(e.y,e.x);float T=1.-c.a;
 vec3 li=sunC*min(sunI,1.2)*(.30*exp(-r/90.)+.20*exp(-r/230.));float W=.06*sin(time*.5);float ra=pow(abs(cos(an*4.+.2+W)),90.)*exp(-r/(150.+18.*sin(time*.9)))*.55+pow(abs(cos(an*7.+.9-W)),60.)*exp(-r/105.)*.36;
 li+=sunC*ra*min(1.,grade.w)*mix(.35,1.,T);col=1.-(1.-clamp(col,0.,1.))*(1.-clamp(li,0.,1.));
 col=mix(col,P*(1.+flash*1.2)*(1.-.22*twi.w)+twi.rgb*twi.w*.05,M);
 if(rain>0.){vec2 r=vec2(q.x,q.y*.9167);float v2=.07*streaks(r,150.,7.5,.10,.16,.30+.3*rain)+.10*streaks(r+3.,78.,7.,.17,.10,.22+.22*rain)+.15*streaks(r+9.,34.,6.2,.30,.050,.10+.14*rain);
  float mist=texture(clouds,vec2(fract(q.x*.5+time*.01),.35)).a;col=mix(col,nacht(vec3(.30,.37,.47),nc)*(.55+.2*mist),rain*(.10+.26*smoothstep(.40,.86,q.y)));col+=vec3(.75,.86,1.)*v2*(.6+.4*rain);}
 if(flash>0.&&boltX.x>0.){float y=q.y;float x=boltX.x;float am=.05;float f=5.;for(int i=0;i<5;i++){float n=floor(y*f)+boltX.y*31.;x+=mix(h21(vec2(n,float(i)))-.5,h21(vec2(n+1.,float(i)))-.5,fract(y*f))*am;am*=.55;f*=2.1;}float dx=abs(q.x-x)*1080.;float k=smoothstep(.06,.12,y)*(1.-smoothstep(hz-.02,hz+.03,v.y))*(1.-M);col+=(vec3(1.)*exp(-dx*.85)+vec3(.55,.45,1.)*exp(-dx*.050)*.36)*flash*1.6*k;}
 col+=(h21(gl_FragCoord.xy+fract(time)*61.)-.5)/255.;o=vec4(col,1.);}
