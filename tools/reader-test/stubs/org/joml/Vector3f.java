package org.joml;
public class Vector3f implements Vector3fc { public float x,y,z; public Vector3f(float x,float y,float z){this.x=x;this.y=y;this.z=z;} public Vector3f mul(float a,float b,float c){x*=a;y*=b;z*=c;return this;} }
