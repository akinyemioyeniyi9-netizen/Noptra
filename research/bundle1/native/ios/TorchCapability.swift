import AVFoundation

/// Read-only capability sample; never locks a device or enables its torch.
struct TorchCapability {
    let deviceType: String
    let hasTorch: Bool
    let torchAvailable: Bool
    let supportsTorchOn: Bool
}

func readTorchCapability() -> TorchCapability? {
    guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back) else {
        return nil
    }
    return TorchCapability(deviceType: device.deviceType.rawValue,
                           hasTorch: device.hasTorch,
                           torchAvailable: device.isTorchAvailable,
                           supportsTorchOn: device.isTorchModeSupported(.on))
}
