package fr.rc4st.assistant.rendu

/* Les shaders du prototype, repris tels quels (le carré d'un négatif est écrit par multiplication). */

const val GRAIN_SOMMET = """#version 300 es
precision highp float;layout(location=0) in vec4 q;layout(location=1) in vec4 l;uniform vec2 K[84];uniform float X;uniform float T,H,A,O,L,P,V,Z,S,px;uniform vec2 C;uniform vec3 foc;out vec4 col;
vec3 teinte(float h){vec3 cy=vec3(.20,.78,.92),bl=vec3(.46,.60,1.),vi=vec3(.66,.34,1.);return h<.5?mix(cy,bl,h*2.):mix(bl,vi,h*2.-1.);}
float carre(float x){return x*x;}

void main(){float u=fract(q.x+T*V*.011*(.4+q.w)*S),w=.05+.2*carre(sin(u*9.+1.)),e=q.w>.9?2.8:1.,t=T*V;
 vec2 p=vec2(.56*sin(u*7.4+.5+.25*sin(t*.2))*(.7+.45*u)+cos(u*14.+q.y*2.4+t*.4)*w*(.3+abs(q.y))*L,1.42-2.7*u);
 p+=vec2(q.y*w*.85,q.z*.10+q.y*.07*sin(u*20.))*e*L;
 float m=clamp(O*2.3,0.,1.),n=clamp(-O*8.,0.,1.),a=u*12.566+t*.2+q.z*.12,b=u*19.+t*.9+q.y*.25,r=.85*sqrt(u)+q.z*.06;
 p=mix(p,vec2(0.,.12)+(.66+q.y*.10*L*e+.03*sin(a*5.+t*2.))*vec2(cos(a),sin(a)),m);p=mix(p,vec2(0.,.12)+r*vec2(cos(b),sin(b)),n);
 p+=A*.5*vec2(sin(p.y*3.+t*.5+q.w*3.),cos(p.x*3.-t*.4+q.w*5.));
 /* l'autre vie du grain : il chemine le long d'un lien */
 vec2 k0=K[int(l.x)],k1=K[int(l.y)],d=k1-k0;float s=fract(l.w+T*V*(.02+.05*q.w)*(q.w>.5?1.:-1.)),z=1.-s;
 vec2 g=z*z*k0+2.*z*s*((k0+k1)*.5+vec2(-d.y,d.x)*l.z)+s*s*k1;g+=vec2(q.y,q.z)*(.004+.030*X+.010*(L-1.))*(e>1.?4.:1.);
 float libre=smoothstep(-.12,.12,X*1.24-.12-fract(q.w*53.));p=mix(g,p,libre);
 vec3 k=teinte(clamp(.5+.5*sin(u*8.+q.y*1.3-.6),0.,1.)),nuit=mix(vec3(.38,.56,1.),vec3(.45,.82,1.),fract(q.w*11.));k=mix(mix(nuit,k,.35+.65*X),k,libre);
 k=mix(k,vec3(1.,.6,.22),step(.94,fract(q.w*37.))*.9);k=mix(k,vec3(1.,.66,.3),Z*.6*step(.4,fract(q.w*13.)));
 float sc=.35+.65*pow(.5+.5*sin(T*(1.+2.*q.w)+q.w*80.),2.),al=.5*(1.+1.1*X*(1.-X)*4.*libre)*sc*mix(.50,smoothstep(0.,.05,u)*smoothstep(1.,.95,u)*(e>1.?.55:1.),libre);
 float bat=exp(-carre((fract(mix(s+q.w,u,libre)-T*V*.16*S)-.5)*8.));al*=1.+P*bat*1.6;float df=distance(p,foc.xy);al*=mix(1.,.14+1.5*exp(-df*df*9.),foc.z);
 col=vec4(k*.75+.2,1.)*al;gl_Position=vec4(p.x+C.x,(p.y+C.y)/H,0.,1.);gl_PointSize=px*(.62+2.2*pow(fract(q.w*7.),14.))*mix(.85,1.,libre);}"""

const val GRAIN_POINT = """#version 300 es
precision mediump float;in vec4 col;out vec4 o;void main(){float r=length(gl_PointCoord-.5)*2.;o=col*exp(-r*r*3.)*step(r,1.);}"""

const val LIEN_SOMMET = """#version 300 es
precision highp float;layout(location=0) in vec4 a;layout(location=1) in vec2 b;uniform vec2 K[84];uniform float X;uniform float T,H,A,O,L,P,V,Z,S,px;uniform vec2 C;uniform vec3 foc;out vec4 col;
vec3 teinte(float h){vec3 cy=vec3(.20,.78,.92),bl=vec3(.46,.60,1.),vi=vec3(.66,.34,1.);return h<.5?mix(cy,bl,h*2.):mix(bl,vi,h*2.-1.);}
float carre(float x){return x*x;}

void main(){float u=float(gl_VertexID)/23.,z=1.-u;vec2 p;float al;
 if(a.w<.5){vec2 k0=K[int(a.x)],k1=K[int(a.y)],d=k1-k0;p=z*z*k0+2.*z*u*((k0+k1)*.5+vec2(-d.y,d.x)*a.z)+u*u*k1;p+=vec2(-d.y,d.x)*.03*sin(u*9.+T+b.x*20.)*z*u*4.*L;
  float s=exp(-carre((fract(u-T*V*.22*(b.x>.5?1.:-1.)+b.x*9.)-.5)*9.));al=(.16+.34*exp(-min(u,z)*7.))*(1.+P*s*3.)*smoothstep(1.05,.25,length(d));}
 else{float g=a.y+.25*sin(T*.7+b.x*30.)+(a.w<1.5?0.:(a.w<2.5?.62:-.55)*smoothstep(.45,1.,u)),l=a.z*u*(a.w<1.5?1.:1.25);p=K[int(a.x)]+l*vec2(cos(g),sin(g));al=.62*(1.-u*.75)*(a.w<1.5?1.:step(.45,u));}
 vec3 k=mix(vec3(.34,.52,1.),teinte(fract(a.x*.137+b.x*.2)),.25+.6*X);k=mix(k,vec3(1.,.62,.24),Z*.5*step(.5,b.x));
 float df=distance(p,foc.xy);al*=b.y*(1.-X)*(1.-X*.1)*.86*mix(1.,.16+1.5*exp(-df*df*9.),foc.z);
 col=vec4(k*al,1.);gl_Position=vec4(p.x+C.x,(p.y+C.y)/H,0.,1.);}"""

const val LIEN_POINT = """#version 300 es
precision mediump float;in vec4 col;out vec4 o;void main(){o=col;}"""

const val HALO_SOMMET = """#version 300 es
precision highp float;layout(location=0) in vec4 e;uniform float H,px;uniform vec2 C;out float f;
void main(){f=e.w;gl_PointSize=e.z*px;gl_Position=vec4(e.x+C.x,(e.y+C.y)/H,0.,1.);}"""

const val HALO_POINT = """#version 300 es
precision highp float;in float f;out vec4 o;void main(){vec2 q=(gl_PointCoord-.5)*2.;float r=length(q);if(r>1.)discard;
float c=exp(-r*r*240.)*1.5+exp(-r*r*34.)*.5+exp(-r*4.2)*.15;c*=1.-smoothstep(.7,1.,r);
float ray=exp(-abs(q.x*q.y)*900.)*exp(-r*5.)*.4;
vec3 t=f<0.?mix(vec3(.30,.48,1.),vec3(.85,.93,1.),exp(-r*r*120.)):mix(vec3(1.,.52,.13),vec3(1.,.90,.70),clamp(exp(-r*r*150.)+ray*.2,0.,1.));o=vec4(t*(c+ray*step(0.,f))*abs(f),1.);}"""

const val ECRAN_SOMMET = """#version 300 es
out vec2 v;void main(){v=vec2(gl_VertexID%2*2,gl_VertexID/2*2);gl_Position=vec4(v*2.-1.,0.,1.);}"""

const val FLOU = """#version 300 es
precision highp float;in vec2 v;uniform sampler2D s;uniform vec2 pas;out vec4 o;
void main(){o=texture(s,v)*.2270+(texture(s,v+pas*1.385)+texture(s,v-pas*1.385))*.3162+(texture(s,v+pas*3.231)+texture(s,v-pas*3.231))*.0703;}"""

const val COMPOSITION = """#version 300 es
precision highp float;in vec2 v;uniform sampler2D s,h,i;uniform float E;out vec4 o;
void main(){vec3 k=texture(s,v).rgb+texture(h,v).rgb*.55+texture(i,v).rgb*.6;k*=E;
k*=smoothstep(0.,.30,v.y)*.9+.1;k=1.-exp(-k*1.55);float m=dot(k,vec3(.3,.5,.2));k=mix(vec3(m),k,1.12);o=vec4(max(k,0.),1.);}"""
