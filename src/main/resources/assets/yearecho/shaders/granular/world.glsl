float worldCohesion(Group g,vec4 surface) {
    float sand=.05+.63*surface.x;
    float snow=.82+.17*max(0.,surface.y);
    return mix(sand,snow,g.props.y)*(g.scene.y<0. ? .25 : 1.);
}

// 各批世界颗粒共用以四格分区为单位的哈希表。坐标以相机所在分区的整数原点为基准，
// 即使世界坐标很大，也能保留小于单粒尺寸的位置精度。
vec3 anchor(Group g) {
    return (g.origin.xyz + vec3(data[0],data[1],data[2]))*16.;
}
int tileAt(vec3 point) {
    ivec3 cell=ivec3(floor(point/64.));
    uint hash=uint(cell.x)*73856093u ^ uint(cell.y)*19349663u ^ uint(cell.z)*83492791u;
    int head=8+int(data[5])*16+int(hash & uint(data[3]));
    for(int t=int(data[head]);t>0;t=int(data[t+3])) {
        if(all(equal(ivec3(data[t],data[t+1],data[t+2]),cell)))return t;
    }
    return 0;
}
vec3 tileLight(int t,vec3 point) {
    vec3 local=clamp(point/16.-vec3(data[t],data[t+1],data[t+2])*4.,vec3(0),vec3(3.9999));
    // Minecraft 按方块存储光照，相邻实心方块内部的光照为零。
    ivec3 cell=ivec3(local);
    float value=data[t+8+cell.x+5*cell.y+25*cell.z];
    return vec3(mod(value,16.),floor(value/16.),0.);
}
