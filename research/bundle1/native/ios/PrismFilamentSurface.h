#import <UIKit/UIKit.h>
NS_ASSUME_NONNULL_BEGIN
/// Decorative GPU surface. No optical hardware access.
@interface PrismFilamentSurface : UIView
@property(nonatomic,copy,nullable) void (^onFirstFrame)(void);
@property(nonatomic,copy,nullable) NSString *audioSceneName;
- (void)setAudioAngle:(double)angle energy:(double)energy lift:(double)lift spark:(double)spark NS_SWIFT_NAME(setAudioPose(angle:energy:lift:spark:));
- (void)setPoseElapsed:(double)elapsed tiltX:(double)x tiltY:(double)y NS_SWIFT_NAME(setPose(elapsed:tiltX:tiltY:));
- (void)stopRendering;
@end
NS_ASSUME_NONNULL_END
