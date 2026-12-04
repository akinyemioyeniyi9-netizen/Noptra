# Bundle 1 — optical feasibility tools

Research tooling, not a projector. No torch activation, no camera capture, no network access and no claim of physical feasibility.

## Reproduce

From the repository root (Python 3.12 recommended):

```sh
python -m venv .venv
# Activate .venv using your platform's usual command.
python -m pip install -r research/bundle1/requirements.txt
python -m pytest -q research/bundle1
python research/bundle1/optics.py synthetic
python research/bundle1/optics.py measurement path/to/local-measurement.json
```

The synthetic negative control has only scalar brightness; the positive control has distinct spatial responses. Neither is actual smartphone data. The solver is a bounded mathematical model only. The measurement analyser never mixes mutually exclusive torch states; even a higher apparent span rank does not establish independent control, colour, temporal fidelity or projectability.

## Measurement format

A local JSON object with schema_version 1, evidence_kind USER_SUPPLIED_UNVERIFIED, device_model, os_version, distance_cm, state_labels (one per distinct permitted setting), ambient (repeats by pixels), captures (states by repeats by pixels), targets (targets by pixels), notes and optional nonnegative noise_floor in singular-value units. All arrays use the same registered, linear, unsaturated intensity grid and units. Record ambient separately, preserve raw captures privately. Targets include ambient in the same intensity units. At least two repeats and states required by the tool; use at least three repeats in the actual experiment. Input is bounded to 16 MB, two million elements per array and a finite comparison work budget. Extremely large magnitudes are rejected to prevent overflow; select consistent scaled intensity units. The analysis does not independently verify source identity, registration, camera linearity or calibration.

Use the approved physical protocol. Do not buy equipment or alter hardware. Keep the phone fixed, use a matte wall, avoid eye exposure, avoid flashing and stop if heat, warnings or abnormal behaviour arise. Use a separate existing observation device or other suitable equipment with fixed exposure/focus if available. If not available, report physical measurements not tested. Record the actual device/OS, source setting, geometry, ambient and exposure; separately characterise measurement noise and saturation. Predeclare thresholds and test conditions before collecting data; never use synthetic results as device evidence. Do not upload personal media or confidential findings to this public repository.

## Native probes

Read-only native probe apps in native/ report documented flash/torch capabilities; no emission or camera permission request. CI builds an unsigned iPhone IPA and Android debug APK; see native/README.md. Build artifacts and installation must be verified separately. Public camera IDs or multiple cameras do not imply independent LED control. Physical testing remains outstanding until demonstrated.

## Scope

The tool is the minimal CPU feasibility baseline. TorchOptics and GPU code are not required yet. An empirical response matrix is only a model. A physical image requires independently controllable spatial output, safe operating conditions and verification. YouTube previews must use the official embedded player; this tool does not retrieve or extract YouTube content. See sources.md.
