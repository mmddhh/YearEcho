#version 430 core
struct Group {
    vec4 origin, rotation, uv, ranges, props, travel, launch, scene, transfer;
};
struct State {
    vec4 pose, previous, rotation, oldRotation, velocity, spin, surface;
};
layout(std430,binding=0) readonly buffer Groups { Group groups[]; };
layout(std430,binding=5) readonly buffer Environment { float data[]; };
vec3 turn(vec4 q,vec3 p) {
    return p+2.*cross(q.xyz,cross(q.xyz,p)+q.w*p);
}
float noise(uint key) {
    key ^= key >> 16; key *= 0x7feb352du; key ^= key >> 15; key *= 0x846ca68bu; key ^= key >> 16;
    return float(key & 65535u)/65535.0-.5;
}
layout(std430,binding=2) readonly buffer History { State history[]; };
layout(std430,binding=3) readonly buffer OutputGrains { vec4 records[]; };
uniform bool joined;
layout(binding=1) uniform sampler2D lightmap;
uniform bool useLightmap;
uniform bool contactPass;
uniform mat4 viewProjection;
uniform float alpha;
out vec3 position;
out vec3 texel;
flat out vec4 sprite;
out vec3 lighting;
flat out float snow;

#include world

vec2 sampleLight(int base,ivec3 cell) {
    float value=data[base+4+cell.x+5*cell.y+25*cell.z];
    return vec2(mod(value,16.),floor(value/16.));
}
vec3 lightAt(Group group,vec3 p) {
    if(group.origin.w==6.) {
        vec3 pos=anchor(group)+p;
        int t=tileAt(pos);
        if(t==0)return vec3(group.props.x);
        vec2 light=tileLight(t,pos).xy;
        if(useLightmap)return textureLod(lightmap,(light+.5)/16.,0.).rgb;
        return vec3(.06+.94*max(light.x,light.y)/15.);
    }
    if(group.scene.y==0.)return vec3(group.props.x);
    int base=int(group.scene.x);
    vec3 origin=vec3(data[base],data[base+1],data[base+2]);
    vec3 cell=clamp((p-origin)/16.,vec3(0),vec3(3.999));
    vec3 t=fract(cell);
    vec2 light=vec2(0);
    for(int i=0;i<8;i++) {
        ivec3 offset=ivec3(i&1,(i>>1)&1,i>>2);
        vec3 weight=mix(1.-t,t,vec3(offset));
        light+=sampleLight(base,ivec3(cell)+offset)*(weight.x*weight.y*weight.z);
    }
    if(useLightmap)return textureLod(lightmap,(light+.5)/16.,0.).rgb;
    return vec3(.06+.94*max(light.x,light.y)/15.);
}
void main() {
    // 普通记录由姿态和漂移量成对组成，紧凑记录紧跟在间接绘制命令头之后。
    vec4 entry=joined ? records[gl_InstanceID+2] :
            vec4(records[2*gl_InstanceID].w,records[2*gl_InstanceID+1].w,0.,-1.);
    Group group=groups[int(entry.y)];
    int slot=int(entry.x);
    State s=history[slot];
    if(s.pose.w<0. || s.surface.w!=0. || s.surface.z<=0.) {
        gl_Position=vec4(2.,2.,2.,1.);
        return;
    }
    vec3 corner=vec3(gl_VertexID&1,(gl_VertexID>>1)&1,(gl_VertexID>>2)&1)-.5;
    vec3 p=mix(s.previous.xyz,s.pose.xyz,alpha);
    if(group.origin.w==6.) {
        vec4 clip=viewProjection*vec4(group.origin.xyz+p/16.,1.);
        // 在计算旋转、噪声、光照和接触阴影前，先逐粒剔除屏幕外的颗粒。
        if(any(greaterThan(abs(clip.xyz),vec3(clip.w+.35)))) {
            gl_Position=vec4(2.,2.,2.,1.);return;
        }
    }
    if(contactPass) {
        // 只有接触水平支撑面的最下层颗粒才投射小片接触阴影。
        vec3 center=group.origin.xyz+p/16.;
        if(group.origin.w!=6. || s.velocity.w<1.99 || dot(center,center)>144.) {
            gl_Position=vec4(2.,2.,2.,1.);return;
        }
        const vec2 corners[6]=vec2[6](vec2(-1,-1),vec2(-1,1),vec2(1,1),vec2(-1,-1),vec2(1,1),vec2(1,-1));
        vec2 patchCoord=corners[gl_VertexID];
        float size=group.transfer.x*smoothstep(0.,1.,s.surface.z);
        texel=vec3(patchCoord,size);
        position=center+vec3(patchCoord.x*.052*size,-.0305,patchCoord.y*.052*size);
        gl_Position=viewProjection*vec4(position,1.);
        return;
    }
    vec4 q=s.rotation;
    if(dot(s.oldRotation,q)<0.)q=-q;
    q=normalize(mix(s.oldRotation,q,alpha));
    int local=joined ? int(entry.z) : gl_InstanceID-int(group.ranges.x);
    uint key=uint(group.props.z)*4099u+uint(local)*3u;
    texel=corner+vec3(local%16,local/256,local/16%16)+.5;
    float scale=group.origin.w==4. ? 1. : .92;
    if(group.origin.w==6.) {
        texel=corner+floor(16.*vec3(noise(key+15u),noise(key+19u),noise(key+23u))+.5)+.5;
        scale=(.94+noise(key+13u)*.19)*group.transfer.x*smoothstep(0.,1.,s.surface.z);
        float distanceToEye=length(group.origin.xyz+p/16.);
        float lod=smoothstep(max(14.,group.transfer.y),max(22.,group.transfer.y+8.),distanceToEye);
        float detail=step(0.,noise(key+21u));
        scale*=mix(1.,1.34*detail,lod);
        scale*=1.-smoothstep(group.transfer.z,group.transfer.z+8.,distanceToEye);
        if(scale<.001) {
            gl_Position=vec4(2.,2.,2.,1.);return;
        }
    }
    if(group.origin.w==0. && group.scene.y>0.)scale*=smoothstep(-94.,-58.,p.y);
    vec3 offset=turn(q,corner)*scale;
    if(entry.w>=0.) {
        vec3 span=history[int(entry.w)].pose.xyz-p;
        vec3 along=normalize(span);
        vec3 side=normalize(cross(along,vec3(0,1,0)));
        vec3 up=cross(side,along);
        // 两端分别收窄。长轴方向采样图集中的两个纹素，
        // 保留原贴图的纹理，避免拉伸单个纹素。
        float endScale=scale*(1.+.12*noise(key+(corner.x<0. ? 31u : 37u)));
        offset=span*(.5+corner.x)+along*corner.x*scale+(up*corner.y+side*corner.z)*endScale;
        texel.x+=corner.x+.5;
    }
    position=group.origin.xyz+(p+offset)/16.;
    sprite=group.uv;
    snow=group.props.y;
    // 以原版光照贴图为基准，湿度、挤压和遮挡造成的总暗化程度有共同上限。
    float occlusion=mix(.12,.075,snow)*min(s.previous.w/7.,1.);
    float contact=.06*(.5-turn(q,corner).y)*step(1.,s.velocity.w);
    float moisture=mix(.09,.04,snow)*s.surface.x;
    float shade=1.-clamp(occlusion+contact+moisture,0.,mix(.18,.11,snow));
    lighting=lightAt(group,p)*shade*(1.+noise(key+7u)*mix(.08,.035,snow));
    gl_Position=viewProjection*vec4(position,1.);
}
