// Räumliche Wolken: Strahlverfolgung durch eine Wolkenschicht, Licht zur Sonne hin abgetastet
uniform sampler3D noise; uniform sampler2D hist; uniform float cov,dens,frame,keep,haze; uniform vec2 drift;
const float B=1.9,H=1.9;
// Wolkenfeld: x = Bedeckung am Ort, y = Höhe der Unterseite (bei geschlossener Decke wellig)
vec2 field(vec2 q){float deck=smoothstep(.60,.80,cov);float big=texture(noise,vec3(q*.021,.37)).r*.65+texture(noise,vec3(q.yx*.055+.3,.71)).r*.35;
 float und=deck>0.?(texture(noise,vec3(q*vec2(.050,.034),.2+time*.0008)).r-.5)*(1.5-7.*clamp(cov-.70,0.,.12))*deck:0.;
 return vec2(clamp(cov+(big-.5)*1.5*(1.-.45*deck),0.,1.),B+.30*deck+und);}
float den(vec3 p,vec2 f,bool fine){float h=(p.y-f.y)/H;if(h<=0.||h>=1.)return 0.;vec3 q=p;q.xz-=drift;
 float topH=mix(.35,1.,f.x);float prof=smoothstep(0.,.10,h)*(1.-smoothstep(topH*.45,topH,h));                // flache Unterseite, runde Oberseite
 float d=texture(noise,q*vec3(.085,.10,.085)+vec3(0.,time*.0016,0.)).r*.62+prof*.50-(1.-f.x)*.95-.28; if(d<=0.)return 0.;
 if(fine){float e=texture(noise,q*.31+vec3(time*.004,-time*.006,0.)).g;float e2=texture(noise,q*.83+vec3(0.,-time*.012,time*.005)).g;
  float k=smoothstep(.02,.28,h);                                                                            // unten faserig, oben blumenkohlartig
  d-=mix(e,1.-e,k)*.20*mix(1.15,.7,h)+mix(e2,1.-e2,k)*.10;}
 return max(d,0.)*dens;}
float hg(float m,float g){return (1.-g*g)/pow(1.+g*g-2.*g*m,1.5)*.25;}
float ign(vec2 p){return fract(52.9829189*fract(dot(p,vec2(.06711056,.00583715))));}
void main(){vec2 qi=img();vec3 d=ray(qi);vec4 res=vec4(0.,0.,0.,1.);vec3 dv=normalize(vec3(d.x,d.y*.47,d.z));
 if(dv.y>.006){float t0=B/dv.y,t1=min((B+H)/dv.y,t0+15.);float m=dot(d,sunD);
  float P=.60*hg(m,.70)+.30*hg(m,-.12)+.34;vec3 ld=normalize(vec3(sunD.x,max(sunD.y,.30),sunD.z));
  const int N=32;float dt=(t1-t0)/float(N);float t=t0+dt*fract(ign(gl_FragCoord.xy)+frame*.61803);
  for(int i=0;i<N;i++,t+=dt){if(res.a<.015||t>60.)break;vec3 p=dv*t;vec2 fl=field(p.xz-drift);float de=den(p,fl,true);if(de<=.001)continue;
   float od=0.,st=.11;vec3 s=p;for(int k=0;k<4;k++){s+=ld*st;od+=den(s,fl,k<2)*st;st*=1.9;}
   float h=(p.y-B)/H;float beer=exp(-od*7.5)*.75+exp(-od*1.7)*.25;float pw=1.-exp(-de*7.);
   vec3 c=lit*beer*P*(.45+1.1*pw)+shade*(.45+.95*h)*(.75+.25*exp(-od*2.));
   float a=1.-exp(-de*dt*9.);c=mix(c,sky(d),1.-exp(-t*haze));
   res.rgb+=c*a*res.a;res.a*=1.-a;}
  float f=smoothstep(.006,.045,dv.y);res.rgb*=f;res.a=1.-(1.-res.a)*f;}
 vec4 cur=vec4(sqrt(min(res.rgb,4.)*.25),1.-res.a);   // Wurzel: passt auch in 8-Bit-Puffer
 o=mix(cur,texture(hist,uv),keep);}
