import Foundation
import AVFoundation
import UIKit
import Combine

@MainActor final class OpticalLab: ObservableObject {
    @Published var level = 0.10
    @Published var distance = 20
    @Published var ack = false
    @Published private(set) var engaged = false
    @Published private(set) var status = "OFF · no command issued"
    @Published private(set) var capability = "Checking documented capabilities"
    @Published private(set) var records: [String] = []
    @Published private(set) var available = false
    @Published private(set) var cooling = false
    private var device: AVCaptureDevice?
    private var deadline: TimeInterval = 0
    private var cooldownUntil: TimeInterval = 0
    private var lastSetting = "No activation recorded"
    private let key = "optovox.observations.v1"
    init() { records = UserDefaults.standard.stringArray(forKey:key) ?? [] }
    var canStart: Bool { available && ack && !engaged && !cooling && ProcessInfo.processInfo.thermalState == .nominal }
    func refresh() {
        guard !engaged else { return }
        device = AVCaptureDevice.default(.builtInWideAngleCamera,for:.video,position:.back)
        available = device?.hasTorch == true && device?.isTorchAvailable == true && device?.isTorchModeSupported(.on) == true && device?.isTorchModeSupported(.off) == true
        capability = "iOS \(UIDevice.current.systemVersion) · Rear wide-angle torch: \(available ? "available" : "unavailable")\nSpatial controls: not established"
    }
    func start() {
        guard canStart, UIApplication.shared.applicationState == .active, LabPolicy.levelAllowed(level), let d=device else { return }
        guard d.isTorchAvailable, !d.isTorchActive else { status="Torch unavailable or already active elsewhere"; return }
        // Mark ownership before issuing the command so failure triggers a stop attempt.
        engaged=true; deadline=ProcessInfo.processInfo.systemUptime+LabPolicy.duration
        do {
            try d.lockForConfiguration()
            defer { d.unlockForConfiguration() }
            try d.setTorchModeOn(level:Float(level))
            lastSetting="Requested \(Int(level*100))% at \(distance) cm"
            status="ON command accepted · \(Int(level*100))% requested"
        } catch { stop("Start command failed") }
    }
    func stop(_ reason:String) {
        guard engaged else { return }
        guard let d=device else { status="STOP uncertain — use system flashlight control"; return }
        do {
            try d.lockForConfiguration()
            defer { d.unlockForConfiguration() }
            d.torchMode = .off
            engaged=false; ack=false
            cooldownUntil=ProcessInfo.processInfo.systemUptime+LabPolicy.cooldown; cooling=true
            status="OFF command issued · "+reason
        } catch {
            status="STOP failed — use system flashlight control; stop experiment"
            ack=false
        }
    }
    func checkSafety() {
        let now=ProcessInfo.processInfo.systemUptime
        if cooling && now >= cooldownUntil { cooling=false }
        if engaged {
            if LabPolicy.expired(now:now, deadline:deadline) { stop("Time limit") }
            else if ProcessInfo.processInfo.thermalState != .nominal { stop("Thermal condition") }
            else if UIApplication.shared.applicationState != .active { stop("Application inactive") }
            else if device?.isTorchAvailable != true { stop("Torch unavailable") }
        }
    }
    func save(_ note:String) {
        guard !engaged, !note.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty else { return }
        let row="USER_SUPPLIED_UNVERIFIED · \(ISO8601DateFormatter().string(from:Date()))\nDistance \(distance) cm · \(lastSetting)\n\(String(note.prefix(500)))"
        records=Array(([row]+records).prefix(100)); UserDefaults.standard.set(records,forKey:key)
    }
    func clear() { records=[]; UserDefaults.standard.removeObject(forKey:key) }
}
