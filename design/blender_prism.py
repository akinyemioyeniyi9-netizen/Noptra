"""Blender authoring entry: blender -b -P design/blender_prism.py -- input.glb output.blend output.glb.
Imports the canonical mesh, adds authoring camera and studio lighting, saves editable scene and exports mesh.
"""
import bpy, sys, math
from mathutils import Vector
args=sys.argv[sys.argv.index("--")+1:]
if len(args)!=3:raise SystemExit("expected input.glb output.blend output.glb")
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath=args[0])
meshes=[o for o in bpy.context.scene.objects if o.type=="MESH"]
if len(meshes)!=7:raise RuntimeError("canonical aperture must have 7 meshes")
scene=bpy.context.scene
def aim(obj,target=(0,0,0)):obj.rotation_euler=(Vector(target)-obj.location).to_track_quat("-Z","Y").to_euler()
for name,pos,power,color in [("Glacial Key",(2,3,4),450,(.60,.85,1)),("Ember Rim",(-3,-1,2),320,(1,.63,.32)),("Soft Fill",(0,-3,3),180,(.82,.92,1))]:
    light=bpy.data.lights.new(name,"AREA");light.energy=power;light.color=color;light.shape="DISK";light.size=3
    obj=bpy.data.objects.new(name,light);scene.collection.objects.link(obj);obj.location=pos;aim(obj)
cam=bpy.data.cameras.new("Optical portrait");obj=bpy.data.objects.new("Optical portrait",cam);scene.collection.objects.link(obj);obj.location=(.4,-.25,3.8);aim(obj);scene.camera=obj
scene.render.resolution_x=1024;scene.render.resolution_y=1024;scene.render.resolution_percentage=100
bpy.ops.wm.save_as_mainfile(filepath=args[1])
bpy.ops.object.select_all(action="DESELECT")
for o in meshes:o.select_set(True)
bpy.ops.export_scene.gltf(filepath=args[2],export_format="GLB",use_selection=True)
