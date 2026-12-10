import fake.*;
import java.lang.reflect.*;
import java.util.*;
import com.assetsextractor.core.*;

/** Tests the core against the real bytecode of LLibrary's ModelBox (see run.sh). */
public class Main {
  static class TestModel extends BasicModelBase {
    public BasicModelRenderer root, chest, head, armL;
    public BasicModelRenderer[] tail = new BasicModelRenderer[2];
  }
  static Constructor<?> ctor;
  static boolean fail = false;

  static void check(String what, boolean ok) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fail = true; }
  static boolean close(float[] a, float[] b){ for(int i=0;i<3;i++) if(Math.abs(a[i]-b[i])>1e-3) return false; return true; }

  static Object box(int tu,int tv,float x,float y,float z,float dx,float dy,float dz,float d,boolean mirror,float tw,float th) throws Exception {
    return ctor.newInstance(tu,tv,x,y,z,dx,dy,dz,d,d,d,mirror,tw,th);
  }

  static Map<String,PartNode> byName(LLibraryReader.Result r) {
    Map<String,PartNode> map = new HashMap<>(); Deque<PartNode> q = new ArrayDeque<>(r.roots);
    while(!q.isEmpty()){ PartNode p=q.poll(); map.put(p.name,p); q.addAll(p.children);} return map;
  }

  @SuppressWarnings("unchecked")
  static Map<String,Object> parse(String text) { return (Map<String,Object>) JsonParser.parse(text); }

  public static void main(String[] a) throws Exception {
    Class<?> mb = Class.forName("com.ilexiconn.llibrary.client.model.tools.AdvancedModelRenderer$ModelBox");
    ctor = mb.getConstructor(int.class,int.class,float.class,float.class,float.class,float.class,float.class,float.class,float.class,float.class,float.class,boolean.class,float.class,float.class);

    // ---- 1. the reader against 60 random boxes built by the real ModelBox
    TestModel m = new TestModel(); m.textureWidth=128; m.textureHeight=64;
    Random r = new Random(42);
    String[] names = {"root","chest","head","armL"};
    BasicModelRenderer[] parts = new BasicModelRenderer[4];
    for (int i=0;i<4;i++) { parts[i]=new BasicModelRenderer(128,64); m.boxList.add(parts[i]); }
    m.root=parts[0]; m.chest=parts[1]; m.head=parts[2]; m.armL=parts[3];
    parts[0].childModels.add(parts[1]); parts[1].childModels.add(parts[2]); parts[1].childModels.add(parts[3]);
    parts[1].defaultPositionY = 5.5f; parts[1].rotationPointY = 7f; parts[2].defaultRotationX = 0.5f; parts[2].defaultPositionX = 2f;
    List<float[]> inputs = new ArrayList<>();
    for (int i=0;i<60;i++) {
      int tu=r.nextInt(80), tv=r.nextInt(30);
      float x=r.nextInt(20)-10, y=r.nextInt(20)-10, z=r.nextInt(20)-10;
      float dx=1+r.nextInt(12), dy=1+r.nextInt(12), dz=1+r.nextInt(12);
      float d = (i%3==0) ? 0.25f*r.nextInt(5) : 0f;
      boolean mir = r.nextBoolean();
      if (i==5) dx = 0;                      // a flat plane
      parts[i%4].cubeList.add(box(tu,tv,x,y,z,dx,dy,dz,d,mir,128,64));
      inputs.add(new float[]{tu,tv,x,y,z,dx,dy,dz,d, mir?1:0, i%4});
    }
    LLibraryReader.Result res = LLibraryReader.read(m);
    Map<String,PartNode> byName = byName(res);
    int bad=0; int[] idx = new int[4];
    for (float[] in : inputs) {
      int pi=(int)in[10]; CubeNode c = byName.get(names[pi]).cubes.get(idx[pi]++);
      boolean ok = c.origin[0]==in[2]&&c.origin[1]==in[3]&&c.origin[2]==in[4]&&c.size[0]==in[5]&&c.size[1]==in[6]&&c.size[2]==in[7]
        && Math.abs(c.inflate[0]-in[8])<1e-4 && Math.abs(c.u-in[0])<0.01 && Math.abs(c.v-in[1])<0.01 && c.uvExact && (in[5]==0 || c.mirror==(in[9]==1));
      if(!ok){ bad++; System.out.println("  mismatch input="+Arrays.toString(in)); }
    }
    check("reader: 60 boxes of the real ModelBox read back exactly ("+res.partCount+" parts, "+res.cubeCount+" cubes, warnings="+res.warnings+")", bad==0 && res.warnings.isEmpty());

    // ---- 2. a part with two parents (Mowzie's groinJoint under waist and under the helper bone groin)
    TestModel m2 = new TestModel(); m2.textureWidth=128; m2.textureHeight=64;
    BasicModelRenderer helper=new BasicModelRenderer(128,64), body=new BasicModelRenderer(128,64), shared=new BasicModelRenderer(128,64), tailPart=new BasicModelRenderer(128,64);
    m2.root=helper; m2.chest=body; m2.head=shared; m2.armL=tailPart;
    m2.boxList.add(helper); m2.boxList.add(body); m2.boxList.add(shared); m2.boxList.add(tailPart);
    helper.childModels.add(shared); body.childModels.add(tailPart); tailPart.childModels.add(shared);
    final Object helperRef = helper;
    LLibraryReader.Result noProbe = LLibraryReader.read(m2), withProbe = LLibraryReader.read(m2, root -> root != helperRef);
    check("multi-parent: without a probe the first parent wins", noProbe.roots.stream().anyMatch(x -> x.name.equals("root") && x.children.stream().anyMatch(c -> c.name.equals("head"))));
    PartNode chestNode = withProbe.roots.stream().filter(x -> x.name.equals("chest")).findFirst().get();
    check("multi-parent: with the probe the shared part is under the drawn branch, the helper is marked not rendered",
      chestNode.children.get(0).children.stream().anyMatch(c -> c.name.equals("head")) && withProbe.roots.stream().anyMatch(x -> x.name.equals("root") && !x.rendered) && withProbe.unrendered.equals(List.of("root")));

    // ---- 3. the model written as a Bedrock geometry file, then read back and written into the model again (nothing edited)
    Map<String,Object> doc = ModelDocument.buildMap("entity","t:t","M","R","t:tex", res);
    String geoText = GeoModel.build(doc, "t");
    Map<String,Object> geo = parse(geoText);
    EditedModel.Result imp = GeoImport.read(geo);
    check("geo.json: valid, "+imp.groups.size()+" bones, "+imp.cubeCount+" cubes, texture "+imp.textureWidth+"x"+imp.textureHeight+", no warnings", imp.groups.size()==4 && imp.cubeCount==60 && imp.textureWidth==128 && imp.warnings.isEmpty());
    LLibraryPatcher.Report rep = LLibraryPatcher.apply(m, res, imp);
    check("patch with the unchanged file: applied, 4 parts, 60 cubes", rep.applied && rep.partsPatched==4 && rep.cubesWritten==60);
    Map<String,PartNode> after = byName(LLibraryReader.read(m));
    int rtBad=0;
    for (PartNode before : byName.values()) {
      PartNode now = after.get(before.name);
      if (now.cubes.size()!=before.cubes.size()) { rtBad++; continue; }
      for (int i=0;i<before.cubes.size();i++) {
        CubeNode x=before.cubes.get(i), y=now.cubes.get(i);
        if(!(close(x.origin,y.origin)&&close(x.size,y.size)&&close(x.inflate,y.inflate)&&Math.abs(x.u-y.u)<0.01&&Math.abs(x.v-y.v)<0.01&&y.uvExact&&(x.size[0]==0||x.mirror==y.mirror))) { rtBad++; System.out.println("  roundtrip mismatch "+before.name+"#"+i); }
      }
    }
    check("round trip: every cube of every part identical after export -> import -> patch", rtBad==0);

    // ---- 4. an edit made in Blockbench: the first cube of the bone "head" gets 2 px wider and a new texture position
    @SuppressWarnings("unchecked") List<Map<String,Object>> bones = (List<Map<String,Object>>) ((Map<String,Object>) ((List<Object>) geo.get("minecraft:geometry")).get(0)).get("bones");
    Map<String,Object> headBone = bones.stream().filter(b -> "head".equals(b.get("name"))).findFirst().get();
    @SuppressWarnings("unchecked") Map<String,Object> cube0 = ((List<Map<String,Object>>) headBone.get("cubes")).get(0);
    @SuppressWarnings("unchecked") List<Object> size = (List<Object>) cube0.get("size"); size.set(0, ((Number) size.get(0)).doubleValue()+2);
    @SuppressWarnings("unchecked") List<Object> uvList = (List<Object>) cube0.get("uv"); uvList.set(0, 10.0); uvList.set(1, 20.0);
    PartNode headBefore = after.get("head");
    LLibraryReader.Result cur = LLibraryReader.read(m);
    LLibraryPatcher.Report rep2 = LLibraryPatcher.apply(m, cur, GeoImport.read(geo));
    CubeNode hb = headBefore.cubes.get(0), ha = byName(LLibraryReader.read(m)).get("head").cubes.get(0);
    check("edit: head cube size.x "+hb.size[0]+" -> "+ha.size[0]+", origin.x unchanged ("+ha.origin[0]+"), uv -> ("+ha.u+", "+ha.v+")",
      rep2.applied && Math.abs(ha.size[0]-(hb.size[0]+2))<1e-3 && Math.abs(ha.origin[0]-hb.origin[0])<1e-3 && Math.abs(ha.size[1]-hb.size[1])<1e-3 && Math.abs(ha.u-10)<0.01 && Math.abs(ha.v-20)<0.01);

    // ---- 5. what Blockbench may do to the file: a bone deleted, a bone added, the old format, a per-face cube
    bones.removeIf(b -> "armL".equals(b.get("name")));
    Map<String,Object> extra = new LinkedHashMap<>(); extra.put("name","newBone"); extra.put("parent","head");
    Map<String,Object> ec = new LinkedHashMap<>(); ec.put("origin", List.of(0.0,0.0,0.0)); ec.put("size", List.of(2.0,2.0,2.0)); ec.put("uv", List.of(0.0,0.0));
    extra.put("cubes", List.of(ec)); bones.add(extra);
    LLibraryReader.Result cur2 = LLibraryReader.read(m);
    LLibraryPatcher.Report rep3 = LLibraryPatcher.apply(m, cur2, GeoImport.read(geo));
    Map<String,PartNode> after3 = byName(LLibraryReader.read(m));
    check("deleted bone clears its part ("+rep3.cleared+"), a new bone merges into the part above ("+rep3.merged+")",
      rep3.applied && rep3.cleared.equals(List.of("armL")) && after3.get("armL").cubes.isEmpty() && rep3.merged.size()==1 && after3.get("head").cubes.size()==cur2.roots.size()*0 + (byName(cur2).get("head").cubes.size()+1));
    Map<String,Object> oldFmt = new LinkedHashMap<>(); oldFmt.put("format_version","1.8.0");
    Map<String,Object> oldGeo = new LinkedHashMap<>(); oldGeo.put("texturewidth",64.0); oldGeo.put("textureheight",32.0);
    Map<String,Object> bone1 = new LinkedHashMap<>(); bone1.put("name","body"); bone1.put("mirror",true);
    Map<String,Object> c1 = new LinkedHashMap<>(); c1.put("origin", List.of(-4.0,12.0,-2.0)); c1.put("size", List.of(8.0,12.0,4.0)); c1.put("uv", List.of(16.0,16.0));
    Map<String,Object> c2 = new LinkedHashMap<>(); c2.put("origin", List.of(0.0,0.0,0.0)); c2.put("size", List.of(1.0,1.0,1.0)); c2.put("uv", new LinkedHashMap<>());
    bone1.put("cubes", List.of(c1,c2)); oldGeo.put("bones", List.of(bone1)); oldFmt.put("geometry.test", oldGeo);
    EditedModel.Result oldRes = GeoImport.read(oldFmt);
    EditedModel.AbsCube oc = oldRes.cubes.get("body").get(0);
    check("old format read, bone-level mirror applied, per-face cube skipped with a warning ("+oldRes.warnings.size()+")",
      oldRes.cubeCount==1 && oldRes.textureWidth==64 && oc.mirror && oldRes.warnings.size()==1 && Math.abs(oc.min[0]+4)<1e-4 && Math.abs(oc.min[1])<1e-4 && Math.abs(oc.min[2]+2)<1e-4);

    // ---- 6. the file for the vanilla-like humanoid arm: the numbers of the Bedrock player (right arm: pivot (-5,22,0), origin x -8, y 12)
    BasicModelRenderer arm = new BasicModelRenderer(64,64); BasicModelRenderer torso = new BasicModelRenderer(64,64);
    TestModel hm = new TestModel(); hm.textureWidth=64; hm.textureHeight=64; hm.root=torso; hm.chest=arm; hm.boxList.add(torso); hm.boxList.add(arm); torso.childModels.add(arm);
    arm.defaultPositionX=-5; arm.defaultPositionY=2; arm.cubeList.add(box(40,16,-3,-2,-2,4,12,4,0,false,64,64));
    Map<String,Object> humanoid = parse(GeoModel.build(ModelDocument.buildMap("entity","t:h","M","R","t:tex", LLibraryReader.read(hm)), "h"));
    @SuppressWarnings("unchecked") Map<String,Object> armBone = ((List<Map<String,Object>>) ((Map<String,Object>) ((List<Object>) humanoid.get("minecraft:geometry")).get(0)).get("bones")).stream().filter(b -> "chest".equals(b.get("name"))).findFirst().get();
    @SuppressWarnings("unchecked") Map<String,Object> armCube = ((List<Map<String,Object>>) armBone.get("cubes")).get(0);
    check("humanoid arm like the Bedrock player: pivot "+armBone.get("pivot")+", cube origin "+armCube.get("origin")+", size "+armCube.get("size"),
      armBone.get("pivot").toString().equals("[-5.0, 22.0, 0.0]") && armCube.get("origin").toString().equals("[-8.0, 12.0, -2.0]") && armCube.get("size").toString().equals("[4.0, 12.0, 4.0]"));

    System.out.println(fail ? "TESTS FAILED" : "all tests passed");
    if (fail) System.exit(1);
  }
}
