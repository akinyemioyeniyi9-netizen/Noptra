#import "PrismFilamentSurface.h"
#import <Metal/Metal.h>
#import <QuartzCore/CAMetalLayer.h>
#import <QuartzCore/CAEAGLLayer.h>
#import <OpenGLES/EAGLDrawable.h>
#import <TargetConditionals.h>
#include <filament/Engine.h>
#include <filament/Camera.h>
#include <filament/View.h>
#include <filament/Viewport.h>
#include <filament/Renderer.h>
#include <filament/SwapChain.h>
#include <filament/Scene.h>
#include <filament/LightManager.h>
#include <gltfio/AssetLoader.h>
#include <gltfio/FilamentInstance.h>
#include <gltfio/Animator.h>
#include <gltfio/FilamentAsset.h>
#include <gltfio/MaterialProvider.h>
#include <gltfio/ResourceLoader.h>
#include <gltfio/materials/uberarchive.h>
#include <utils/EntityManager.h>
#include <utils/NameComponentManager.h>
#include <cmath>
#include <algorithm>

using namespace filament;
using namespace filament::gltfio;
using utils::Entity;
using utils::EntityManager;

@implementation PrismFilamentSurface {
    Engine *_engine;
    Renderer *_renderer;
    Scene *_scene;
    filament::View *_view;
    Camera *_camera;
    SwapChain *_chain;
    AssetLoader *_loader;
    ResourceLoader *_resources;
    MaterialProvider *_materials;
    utils::NameComponentManager *_names;
    FilamentAsset *_asset;
    Entity _cameraEntity, _key, _fill;
    CADisplayLink *_clock;
    double _elapsed, _tiltX, _tiltY, _audioAngle, _audioEnergy, _audioLift, _audioSpark;
    BOOL _attempted, _first;
}
+ (Class)layerClass {
#if TARGET_OS_SIMULATOR && defined(__x86_64__)
    // Intel simulator Metal argument encoding crashes inside MTLSimDriver.
    // Use Filament's supported OpenGL ES backend and matching drawable layer.
    return CAEAGLLayer.class;
#else
    return CAMetalLayer.class;
#endif
}
- (instancetype)initWithFrame:(CGRect)frame {
    if ((self=[super initWithFrame:frame])) {
        self.opaque=NO; self.userInteractionEnabled=NO;self.isAccessibilityElement=NO;
        self.backgroundColor=UIColor.clearColor;
        self.alpha=0.001; _elapsed=2600;
#if TARGET_OS_SIMULATOR && defined(__x86_64__)
        CAEAGLLayer *layer=(CAEAGLLayer*)self.layer;
        layer.opaque=YES;
        layer.drawableProperties=@{kEAGLDrawablePropertyRetainedBacking:@NO,kEAGLDrawablePropertyColorFormat:kEAGLColorFormatRGBA8};
#else
        CAMetalLayer *layer=(CAMetalLayer*)self.layer;
        layer.pixelFormat=MTLPixelFormatBGRA8Unorm;
        layer.opaque=NO;
#endif
#if TARGET_OS_SIMULATOR
        // Intel-hosted simulator graphics are virtualised; avoid device-scale render pressure.
        self.contentScaleFactor=1.0;
#else
        self.contentScaleFactor=UIScreen.mainScreen.scale;
#endif
    }
    return self;
}
- (void)setPoseElapsed:(double)elapsed tiltX:(double)x tiltY:(double)y {
    _elapsed=std::clamp(std::isfinite(elapsed)?elapsed:2600.0,0.0,2600.0);
    _tiltX=std::clamp(std::isfinite(x)?x:0.0,-14.0,14.0);
    _tiltY=std::clamp(std::isfinite(y)?y:0.0,-14.0,14.0);
}
- (void)setAudioAngle:(double)angle energy:(double)energy lift:(double)lift spark:(double)spark {
    _audioAngle=std::isfinite(angle)?angle:0;
    _audioEnergy=std::clamp(std::isfinite(energy)?energy:0.0,0.0,1.0);
    _audioLift=std::clamp(std::isfinite(lift)?lift:0.0,0.0,1.0);
    _audioSpark=std::clamp(std::isfinite(spark)?spark:0.0,0.0,1.0);
}
- (void)didMoveToWindow {
    [super didMoveToWindow];
    if (!self.window) { [self stopRendering];return; }
    [self setNeedsLayout];
}
- (void)layoutSubviews {
    [super layoutSubviews];
    if (!self.window || self.bounds.size.width<1 || self.bounds.size.height<1) return;
    if (!_engine && !_attempted) [self prepareRenderer];
    if (!_engine || !_camera) return;
    const uint32_t w=std::max(1u,(uint32_t)(self.bounds.size.width*self.contentScaleFactor));
    const uint32_t h=std::max(1u,(uint32_t)(self.bounds.size.height*self.contentScaleFactor));
#if !(TARGET_OS_SIMULATOR && defined(__x86_64__))
    ((CAMetalLayer*)self.layer).drawableSize=CGSizeMake(w,h);
#endif
    _view->setViewport({0,0,w,h});
    _camera->setLensProjection(40.0,double(w)/h,0.05,100.0);
}
- (void)prepareRenderer {
    _attempted=YES;
#if !(TARGET_OS_SIMULATOR && defined(__x86_64__))
    if (!MTLCreateSystemDefaultDevice()) return;
#endif
    NSURL *url=[NSBundle.mainBundle URLForResource:(self.audioSceneName ?: @"prism") withExtension:@"glb"];
    NSData *data=url?[NSData dataWithContentsOfURL:url]:nil;
    if (!data || data.length>1024*1024) return;
#if TARGET_OS_SIMULATOR && defined(__x86_64__)
    _engine=Engine::create(Engine::Backend::OPENGL);
#else
    _engine=Engine::create(Engine::Backend::METAL);
#endif
    if (!_engine) return;
    _renderer=_engine->createRenderer(); _scene=_engine->createScene();_view=_engine->createView();
    auto &em=EntityManager::get();
    _cameraEntity=em.create(); _camera=_engine->createCamera(_cameraEntity);
    _view->setScene(_scene);_view->setCamera(_camera);
    _view->setBlendMode(filament::View::BlendMode::TRANSLUCENT);
    _camera->setExposure(16.0f,1.0f/125.0f,100.0f);
#if TARGET_OS_SIMULATOR && defined(__x86_64__)
    _chain=_engine->createSwapChain((__bridge void*)self.layer);
    Renderer::ClearOptions clear;clear.clearColor={0,0,0,1};
#else
    _chain=_engine->createSwapChain((__bridge void*)self.layer, SwapChain::CONFIG_TRANSPARENT);
    Renderer::ClearOptions clear;clear.clearColor={0,0,0,0};
#endif
    clear.clear=true;_renderer->setClearOptions(clear);
    _materials=createUbershaderProvider(_engine,UBERARCHIVE_DEFAULT_DATA,UBERARCHIVE_DEFAULT_SIZE);
    _names=new utils::NameComponentManager(em);
    _loader=AssetLoader::create({_engine,_materials,_names,&em});
    _resources=new ResourceLoader({.engine=_engine,.normalizeSkinningWeights=true});
    _asset=_loader->createAsset(static_cast<const uint8_t*>(data.bytes),static_cast<uint32_t>(data.length));
    if (!_asset) { [self stopRendering];return; }
    _resources->loadResources(_asset);
    _scene->addEntities(_asset->getEntities(),_asset->getEntityCount());
    _asset->releaseSourceData();
    _key=em.create();_fill=em.create();
    LightManager::Builder(LightManager::Type::DIRECTIONAL).color({.84f,.94f,1.f}).intensity(110000.f).direction({-.36f,-.48f,-.8f}).castShadows(false).build(*_engine,_key);
    LightManager::Builder(LightManager::Type::DIRECTIONAL).color({1.f,.71f,.43f}).intensity(28000.f).direction({.68f,.24f,-.69f}).castShadows(false).build(*_engine,_fill);
    _scene->addEntity(_key);_scene->addEntity(_fill);
    _clock=[CADisplayLink displayLinkWithTarget:self selector:@selector(render:)];
#if TARGET_OS_SIMULATOR
    _clock.preferredFramesPerSecond=15;
#else
    _clock.preferredFramesPerSecond=30;
#endif
    [_clock addToRunLoop:NSRunLoop.mainRunLoop forMode:NSRunLoopCommonModes];
}
- (void)render:(CADisplayLink*)sender {
    if (!_engine || !_chain || !_asset || !self.window || UIApplication.sharedApplication.applicationState!=UIApplicationStateActive) return;
    double p=_elapsed/2600.0;
    double yaw=(1-p)*.8+_tiltY*.0174532925,pitch=(1-p)*.25+_tiltX*.0174532925;
    if (self.audioSceneName) {
        double d=4.35-0.52*_audioEnergy;
        _camera->lookAt({std::sin(_audioAngle)*d,std::sin(_audioAngle*0.5)*0.65+0.40*_audioLift,std::cos(_audioAngle)*d},{0,0,0},{0,1,0});
        auto &lights=_engine->getLightManager();
        lights.setIntensity(lights.getInstance(_key),float(108000.0+26000.0*_audioSpark));
        lights.setIntensity(lights.getInstance(_fill),float(32000.0+10000.0*_audioLift));
    } else {
        _camera->lookAt({std::sin(yaw)*4.2,std::sin(pitch)*4.2,4.2},{0,0,0},{0,1,0});
    }
    auto animator=_asset->getInstance()->getAnimator();
    if (animator && animator->getAnimationCount()>0) {animator->applyAnimation(0,float(_elapsed/1000.0));animator->updateBoneMatrices();}
    if (_renderer->beginFrame(_chain)) {
        _renderer->render(_view);_renderer->endFrame();
        if (!_first) {
            // Do not emit first-frame evidence before the backend has executed the commands.
            _engine->flushAndWait();
            _first=YES;self.alpha=1;if(self.onFirstFrame)self.onFirstFrame();
        }
    }
}
- (void)stopRendering {
    [_clock invalidate];_clock=nil;self.alpha=0.001;
    if (!_engine) return;
    if (_asset) {_scene->removeEntities(_asset->getEntities(),_asset->getEntityCount());_loader->destroyAsset(_asset);_asset=nullptr;}
    delete _resources;_resources=nullptr;
    if (_loader) AssetLoader::destroy(&_loader);
    if (_materials) {_materials->destroyMaterials();delete _materials;_materials=nullptr;}
    delete _names;_names=nullptr;
    auto &em=EntityManager::get();
    if (_key) {_engine->destroy(_key);em.destroy(_key);}
    if (_fill) {_engine->destroy(_fill);em.destroy(_fill);}
    if (_view)_engine->destroy(_view);
    if (_camera) {_engine->destroyCameraComponent(_cameraEntity);em.destroy(_cameraEntity);}
    if (_scene)_engine->destroy(_scene);
    if (_renderer)_engine->destroy(_renderer);
    if (_chain)_engine->destroy(_chain);
    Engine::destroy(&_engine);
    _view=nullptr;_camera=nullptr;_scene=nullptr;_renderer=nullptr;_chain=nullptr;_first=NO;_attempted=NO;
}
- (void)dealloc { [self stopRendering]; }
@end
