/** Capacity of the texture that carries the strands: columns along x, strands along y. */
export const MAX_COLUMNS = 256;
export const MAX_STRANDS = 16;
/** Distance between two columns in the space the fibres are drawn in. */
export const COLUMN_STEP = 4;
export const POINTS_PER_FIBRE = 26;

export const FIBRE_VERTEX = `#version 300 es
precision highp float;
precision highp sampler2D;
layout(location=0) in vec2 v;
layout(location=1) in vec4 f;
layout(location=2) in vec4 g;
uniform mat4 VP;
uniform sampler2D D;
uniform vec3 C[16];
uniform float B[16];
uniform float NOW,ns,fs,LANE;
uniform vec2 res,shift,mouse;
uniform vec2 pl;
uniform float T,rt,knot,kc,ka,cx,rng,pw,loose,fan,sel,selK,grow,W,gain,foc,ap,mk,H,px,ps,pk;
out vec3 col;
out float a;
out float e;
const float S=4.;
float F;
float pr(float s,float i) {
  return i<0.||i>255.?0.:texelFetch(D,ivec2(int(i),int(s)),0).r;
}
vec2 bump(float s,float x) {
  float q=x/S,i=floor(q),d=q-i;
  float b0=exp(-d*d*7.),b1=exp(-(1.-d)*(1.-d)*7.);
  return vec2(max(pr(s,i)*b0,pr(s,i+1.)*b1),max(b0,b1));
}
float hP;
float act(float s,float x) {
  float q=clamp(x/S,0.,NOW),i=floor(q),d=q-i;
  d=d*d*(3.-2.*d);
  return mix(texelFetch(D,ivec2(int(i),int(s)),0).g,texelFetch(D,ivec2(int(min(i+1.,NOW)),int(s)),0).g,d);
}
vec3 path(float x) {
  float s=f.x;
  F=mix(1.,fs,fan);
  float X=x*F;
  vec2 b=bump(s,x);
  hP=b.x;
  float fut=smoothstep((NOW-.55)*S,(NOW+1.6)*S,x);
  float an=s*6.2832/ns+x*.115+.55*sin(x*.13+s*1.7);
  float R=(1.28+.016*ns+.3*sin(x*.23+s*2.1))*(1.-.2*b.y)*(1.-.93*b.x);
  vec2 c=vec2(cos(an),sin(an))*R;
  float br=smoothstep(B[int(s)]*S*fs-1.,B[int(s)]*S*fs+9.,x*fs);
  vec2 cf=vec2(((ns-1.)*.5-s)*LANE*br,0.);
  c=mix(c,cf,fan);
  float r=mix(.44*sqrt(8./max(ns,6.))*(1.-.35*b.y),LANE*(.035+.62*act(s,x)),fan)*sqrt(f.y);
  r*=1.+fut*1.6*(1.-fan);
  float p=f.z*6.283+X*(.42+.3*g.x)*(1.-.75*fan);
  vec2 o=vec2(cos(p),sin(p))*r;
  float n=(1.-.6*b.x*(1.-fan))*(1.+1.6*fan*(.2+act(s,x)));
  o+=n*.075*vec2(sin(X*1.15+g.y*40.+T*.35),cos(X*.93+g.z*37.-T*.3));
  vec2 fly=vec2(sin(x*.31+g.y*61.+T*.13),cos(x*.27+g.z*53.-T*.11))*(1.1+3.4*g.x)+vec2(sin(x*.9+g.z*21.),cos(x*.8+g.y*33.))*.5;
  c=mix(c+o,fly,loose*(.55+.45*g.w));
  float pt0=pl.y;
  float dd=abs(x-pl.x)*F;
  float wv=exp(-pow((dd-pt0*9.)*.55,2.))*exp(-pt0*1.5)*step(0.,pt0);
  c+=vec2(1.,.45)*wv*.75*sin(dd*2.6-pt0*24.)*(1.+2.*fan);
  return vec3(X,c.x,c.y);
}
vec3 kn(float t) {
  return vec3(cos(t),sin(t),0.)*1.62;
}
vec3 pos(float x,float k) {
  vec3 p=path(x);
  if(knot<.002)return p;
  float t=k*3.14159265;
  vec3 c=kn(t),n=vec3(cos(t),sin(t),0.),b=vec3(0.,0.,1.);
  float an=f.x*.7854+t*2.+.5*sin(t*3.+T*.2);
  float br=.5+.5*sin(t*4.+f.x*2.3562+T*.3);
  float R=.1+.34*br;
  float q=f.z*6.283+t*3.;
  float rr=(.04+.15*br)*sqrt(f.y);
  float brt=1.+.02*sin(T*.7);
  vec3 z=(c+(n*cos(an)+b*sin(an))*R+(n*cos(q)+b*sin(q))*rr)*brt+.025*vec3(sin(t*7.+g.y*30.+T*.6),cos(t*6.+g.z*30.),sin(t*5.+g.w*30.));
  float ti=.42*sin(ka*.6)*rt,tj=.3*cos(ka*.47)*rt-.32*rt;
  z=vec3(z.x*cos(ti)+z.z*sin(ti),z.y,-z.x*sin(ti)+z.z*cos(ti));
  z=vec3(z.x,z.y*cos(tj)-z.z*sin(tj),z.y*sin(tj)+z.z*cos(tj));
  vec3 fl=vec3(sin(t*(1.+2.*g.x)+g.y*61.),cos(t*(1.5+g.z)+g.z*53.),sin(t*2.+g.w*47.))*(1.6+2.6*g.x);
  z=mix(z,fl,loose*(.5+.5*g.w));
  return mix(p,vec3(kc,0.,0.)+z,knot);
}
void main() {
#ifdef PT
  float j=float(gl_VertexID);
  float k=fract(j/PT+g.y+T*(.006+.012*g.x))*2.-1.;
#else
  float k=v.x;
#endif
  float x=cx+rng*sign(k)*pow(abs(k),pw);
  float x0=f.w;
  float xe=(NOW+mix(.35+1.9*g.w,.1+.3*g.w,fan))*S;
  x=clamp(x,x0,xe);
  vec3 p=pos(x,k);
  float P=hP*(1.-knot);
  vec3 q=pos(x+.03/mix(1.,fs,fan),k+.003);
  vec4 A=VP*vec4(p,1.),Q=VP*vec4(q,1.);
  gl_PointSize=1.;
  if(A.w<.15) {
    gl_Position=vec4(2.,2.,2.,1.);
    a=0.;
    e=0.;
    col=vec3(0.);
    return;
  }
  vec2 na=A.xy/A.w,nq=Q.xy/max(Q.w,.1);
  vec2 asp=vec2(res.x/res.y,1.);
  vec2 sc=na+shift;
  vec2 dm=(sc-mouse)*asp;
  float near=exp(-dot(dm,dm)*16.)*mk;
  sc+=normalize(dm+1e-4)*near*.05/asp;
  vec2 dir=normalize((nq-na)*asp+1e-6);
  vec2 nn=vec2(-dir.y,dir.x);
  float w=W*(.55+.9*g.x)*H/A.w*res.y*.5;
  float coc=min(abs(A.w-foc)/A.w*ap*res.y*.02,res.y*.02);
#ifdef PT
  float z=fract(j*.618+g.z);
  float sz=(1.1+3.2*z*z*z)*mix(1.,.8,fan)*res.y/900.+coc*.9;
  gl_PointSize=sz;
  a=gain*(1.4+5.*z*z*z)*pow(1.4/(1.4+coc),1.6);
  e=0.;
  sc+=nn/asp*(fract(j*.37+g.w)-.5)*.02*(1.+near*5.);
  gl_Position=vec4(sc,0.,1.);
#else
  float full=max(w,1.05)+coc;
  a=w/full*gain;
  e=v.y;
  gl_Position=vec4(sc+nn/asp*v.y*full*2./res.y,0.,1.);
#endif
  float fade=smoothstep(x0,x0+2.5/F,x)*(1.-smoothstep(xe-mix(6.,2.2/fs,fan),xe,x))*(1.-smoothstep(grow-3.,grow,x));
  float edge=1.-smoothstep(.86,1.,abs(k));
  fade=mix(fade,1.,knot);
  edge=mix(edge,1.,knot);
  float ph=fract(mix(x*F*.04,k,knot)-T*(.05+.05*g.y)+g.z*9.);
  float gl1=exp(-pow((ph-.5)*34.,2.))+.35*smoothstep(.2,.5,ph)*step(ph,.5);
  float pd=(x-px)*F;
  float on=ps<-.5?1.:step(abs(f.x-ps),.5);
  float hit=exp(-pd*pd*.35)*pk*on+exp(-pow((x-grow+2.),2.)*.25)*step(grow,99.)*1.2+exp(-pow((abs(x-pl.x)*F-pl.y*9.)*.8,2.))*exp(-pl.y*1.6)*step(0.,pl.y)*(1.-knot)*.5;
  float s1=mix(1.,step(abs(f.x-sel),.5)*1.35+.035,selK);
  a*=fade*edge*s1*(.16+.95*g.w*g.w+1.7*gl1+.55*P*(1.-fan)+1.1*near+2.6*hit);
  vec3 c0=C[int(f.x)];
  col=mix(c0,vec3(1.),clamp(.5*gl1*P*(1.-fan)+.45*min(hit,1.)+.15*near,0.,.65));
}`;

export const FIBRE_FRAGMENT = `#version 300 es
precision highp float;
in vec3 col;
in float a;
in float e;
uniform float inkm;
out vec4 o;
void main() {
#ifdef PT
  vec2 q=gl_PointCoord*2.-1.;
  float s=exp(-dot(q,q)*3.)-.05;
#else
  float s=exp(-e*e*3.2)-.04;
#endif
  vec3 c=mix(col,1.03-col,inkm);
  o=vec4(c*a*max(s,0.),1.);
}`;

export const QUAD_VERTEX = `#version 300 es
layout(location=0) in vec2 v;
out vec2 u;
void main() {
  u=v*.5+.5;
  gl_Position=vec4(v,0.,1.);
}`;

export const BLUR_FRAGMENT = `#version 300 es
precision highp float;
in vec2 u;
uniform sampler2D t;
uniform vec2 d;
out vec4 o;
void main() {
  vec3 c=texture(t,u).rgb*.227;
  c+=(texture(t,u+d*1.385).rgb+texture(t,u-d*1.385).rgb)*.316;
  c+=(texture(t,u+d*3.231).rgb+texture(t,u-d*3.231).rgb)*.0703;
  o=vec4(c,1.);
}`;

export const COMPOSE_FRAGMENT = `#version 300 es
precision highp float;
in vec2 u;
uniform sampler2D t,b;
uniform float inkm;
uniform vec2 res,gc;
out vec4 o;
float h(vec2 p) {
  return fract(sin(dot(p,vec2(12.99,78.23)))*43758.5);
}
void main() {
  vec3 s=texture(t,u).rgb,g=texture(b,u).rgb;
  vec2 q=(u-gc)*vec2(res.x/res.y,1.);
  float r=length(q);
  vec3 bg=mix(vec3(.16,.075,.22),vec3(.0706,.0392,.1176),smoothstep(0.,.85,r));
  vec3 hh=s*1.25+g*.55;
  float mx=max(max(hh.r,hh.g),max(hh.b,1e-4));
  vec3 tm=hh/mx*(1.-exp(-mx));
  tm=mix(tm,vec3(1.),.62*smoothstep(1.3,5.5,mx));
  vec3 dk=bg+tm*(1.-bg);
  vec3 lt=vec3(.965,.949,.969)*exp(-(s*.95+g*.12));
  o=vec4(mix(dk,lt,inkm)+(h(gl_FragCoord.xy)-.5)/200.,1.);
}`;

/** The same fibre program drawn as drifting points instead of a ribbon. */
export function asPoints(source: string): string {
  return source.replace(
    "#version 300 es",
    `#version 300 es\n#define PT ${POINTS_PER_FIBRE}.`,
  );
}
