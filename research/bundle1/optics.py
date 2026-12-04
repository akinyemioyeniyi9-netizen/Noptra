"""Feasibility analysis only. No device controls or projection claims."""
import argparse
import json
from pathlib import Path
import numpy as np
from scipy.optimize import lsq_linear

MAX_ELEMENTS = 2_000_000
MAX_COMPARISON_WORK = 20_000_000
MAX_INTENSITY = 1e12

def array(value, ndim, name):
    a = np.asarray(value, dtype=np.float64)
    if a.ndim != ndim or not a.size or a.size > MAX_ELEMENTS or not np.isfinite(a).all() or np.max(np.abs(a)) > MAX_INTENSITY:
        raise ValueError(f"Invalid {name}: expected finite nonempty {ndim}D data")
    return a

def analyze_states(ambient, captures, targets, noise_floor=0.0):
    """Each state is a mutually exclusive observed setting; never mix states."""
    b = array(ambient, 2, "ambient")  # repeat, pixel
    x = array(captures, 3, "captures")  # state, repeat, pixel
    t = array(targets, 2, "targets")  # target, pixel
    if b.shape[0] < 2 or x.shape[1] < 2 or x.shape[0] < 2:
        raise ValueError("Need >=2 states and >=2 repeats per state and ambient")
    if b.shape[1] != x.shape[2] or t.shape[1] != x.shape[2]:
        raise ValueError("Pixel grids must match")
    if isinstance(noise_floor, bool) or not isinstance(noise_floor, (int,float)) or not np.isfinite(noise_floor) or noise_floor < 0:
        raise ValueError("Noise floor must be finite and nonnegative")
    mean = x.mean(axis=1)
    h = (mean - b.mean(axis=0)).T
    # Empirical repeat variability, not a statistical confidence bound.
    repeat_noise = np.linalg.norm(x - mean[:, None, :], axis=2).max()
    ambient_noise = np.linalg.norm(b - b.mean(axis=0), axis=1).max()
    threshold = max(float(noise_floor), float(np.sqrt(x.shape[0]) * (repeat_noise + ambient_noise)))
    s = np.linalg.svd(h, compute_uv=False)
    numerical = np.finfo(float).eps * max(h.shape) * s[0]
    threshold = max(threshold, float(numerical))
    if mean.shape[0] * t.shape[0] * t.shape[1] > MAX_COMPARISON_WORK:
        raise ValueError('Comparison exceeds analysis work limit; reduce grid or targets')
    # Avoid allocating state x target x pixel tensor.
    nearest, rmses = [], []
    for target in t:
        distances = np.linalg.norm(mean-target, axis=1)
        index = int(np.argmin(distances))
        nearest.append(index)
        rmses.append(float(distances[index] / np.sqrt(t.shape[1])))
    return {
        "state_count": int(x.shape[0]),
        "pixel_count": int(x.shape[2]),
        "singular_values": s.tolist(),
        "empirical_noise_threshold": threshold,
        "apparent_span_rank": int(np.count_nonzero(s > threshold)),
        "nearest_measured_state": nearest,
        "target_rmse": rmses,
        "interpretation": "Measured-state span is not independent actuator count. Nearest state uses no mixing. Noise threshold is heuristic, not a confidence bound.",
    }

def bounded_model(h, ambient, target, upper):
    """Only for a separately justified independently controllable linear model."""
    h = array(h, 2, "response matrix")
    b = array(ambient, 1, "ambient")
    t = array(target, 1, "target")
    upper = array(upper, 1, "upper bounds")
    if h.shape != (b.size, upper.size) or t.shape != b.shape or np.any(upper <= 0):
        raise ValueError("Incompatible dimensions or nonpositive upper bounds")
    result = lsq_linear(h, t-b, bounds=(0, upper), method="bvls", tol=1e-10)
    if not result.success:
        raise RuntimeError("Bounded solver failed")
    prediction = h @ result.x + b
    return {"controls": result.x.tolist(), "prediction": prediction.tolist(),
            "rmse": float(np.sqrt(np.mean((prediction-t)**2))),
            "interpretation": "Model prediction, not an optical observation or hardware command."}

def synthetic():
    # Both examples are invented arrays, not measurements or device predictions.
    t = [[1,0,1,0],[0,1,0,1]]
    b = np.zeros((3,4))
    scalar = np.repeat(np.array([[.25]*4,[.5]*4,[1.]*4])[:,None,:],3,axis=1)
    spatial = np.repeat(np.array(t)[:,None,:],3,axis=1)
    return {"evidence_kind":"SYNTHETIC_ONLY", "scalar_control":analyze_states(b,scalar,t),
            "spatial_control":analyze_states(b,spatial,t),
            "bounded_model":bounded_model(np.eye(4), np.zeros(4),t[0],np.ones(4))}

def measurement(path):
    # Local data only; no pickle, network, secrets or device identifiers required.
    if path.stat().st_size > 16_000_000:
        raise ValueError("Input exceeds 16 MB")
    data = json.loads(path.read_text(encoding="utf-8"))
    required = {"schema_version","evidence_kind","device_model","os_version","distance_cm","state_labels","ambient","captures","targets","notes"}
    if not isinstance(data, dict) or not required.issubset(data) or data["schema_version"] != 1:
        raise ValueError("Invalid measurement schema")
    if data["evidence_kind"] != "USER_SUPPLIED_UNVERIFIED":
        raise ValueError("Use USER_SUPPLIED_UNVERIFIED for external input")
    for key in ("device_model","os_version","notes"):
        if not isinstance(data[key], str) or not data[key].strip():
            raise ValueError(f"Missing {key}")
    d = data["distance_cm"]
    if isinstance(d,bool) or not isinstance(d,(float,int)) or not np.isfinite(d) or d <= 0:
        raise ValueError("Invalid distance")
    labels = data["state_labels"]
    if not isinstance(labels,list) or any(not isinstance(v,str) or not v.strip() for v in labels) or len(set(labels)) != len(labels):
        raise ValueError("State labels must be unique nonempty strings")
    result = analyze_states(data["ambient"], data["captures"], data["targets"], data.get("noise_floor",0.0))
    if len(labels) != result["state_count"]:
        raise ValueError("State labels do not match captures")
    return {"evidence_kind":data["evidence_kind"],"device_model":data["device_model"],
            "os_version":data["os_version"],"distance_cm":d,"state_labels":labels,
            "analysis":result,"limitations":"Input provenance and optical setup require independent verification."}

def main():
    p = argparse.ArgumentParser(description=__doc__)
    sub = p.add_subparsers(dest="mode", required=True)
    sub.add_parser("synthetic")
    m = sub.add_parser("measurement")
    m.add_argument("path", type=Path)
    args = p.parse_args()
    try:
        report = synthetic() if args.mode == "synthetic" else measurement(args.path)
        print(json.dumps(report, indent=2, allow_nan=False))
    except (ValueError, TypeError, KeyError, OSError, RuntimeError, np.linalg.LinAlgError) as exc:
        p.exit(2, f"Analysis failed: {exc}\n")

if __name__ == "__main__":
    main()
