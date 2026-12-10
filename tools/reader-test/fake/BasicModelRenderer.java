package fake;
import java.util.*;
public class BasicModelRenderer {
  public float rotationPointX, rotationPointY, rotationPointZ, rotateAngleX, rotateAngleY, rotateAngleZ;
  public float defaultPositionX, defaultPositionY, defaultPositionZ, defaultRotationX, defaultRotationY, defaultRotationZ;
  public float scaleX=1, scaleY=1, scaleZ=1, opacity=1;
  public boolean showModel = true;
  private float textureWidth, textureHeight;
  public final List<Object> cubeList = new ArrayList<>();
  public final List<Object> childModels = new ArrayList<>();
  public BasicModelRenderer(float tw, float th){ textureWidth=tw; textureHeight=th; }
}
