import json
import numpy as np
import pytest
from optics import analyze_states, bounded_model, measurement, synthetic

def test_scalar_not_spatial():
    r = synthetic()
    assert r["evidence_kind"] == "SYNTHETIC_ONLY"
    assert r["scalar_control"]["apparent_span_rank"] == 1
    assert min(r["scalar_control"]["target_rmse"]) >= .49

def test_positive_control():
    r = synthetic()["spatial_control"]
    assert r["apparent_span_rank"] == 2
    assert r["target_rmse"] == [0.,0.]
    assert r["nearest_measured_state"] == [0,1]

def test_bounds():
    r = bounded_model(np.eye(2),[.1,.1],[3,-1],[.5,.5])
    assert np.allclose(r["controls"], [.5,0])
    assert np.allclose(r["prediction"], [.6,.1])

def test_ambient_subtraction():
    b = np.ones((3,2))*.1
    x = np.repeat(np.array([[.6,.1],[.1,.6]])[:,None,:],3,axis=1)
    r = analyze_states(b,x,[[.6,.1]])
    assert r["apparent_span_rank"] == 2
    assert r["target_rmse"] == pytest.approx([0.], abs=1e-12)

def test_noise_floor():
    b = np.zeros((2,2))
    x = [[[.5,.5],[.5,.5]],[[.5,.51],[.5,.51]]]
    assert analyze_states(b,x,[[.5,.5]],noise_floor=.02)["apparent_span_rank"] == 1

@pytest.mark.parametrize("bad", [[],[[1]],[[float("nan"),0],[0,0]],[[0,0],[0,0,0]]])
def test_invalid_ambient(bad):
    with pytest.raises((ValueError,TypeError)):
        analyze_states(bad, [[[1,0],[1,0]],[[0,1],[0,1]]], [[1,0]])

def test_measurement_schema(tmp_path):
    p = tmp_path/"m.json"
    data = dict(schema_version=1,evidence_kind="USER_SUPPLIED_UNVERIFIED",device_model="example",
                os_version="example",distance_cm=5,state_labels=["A","B"],
                ambient=[[0,0],[0,0]],captures=[[[1,0],[1,0]],[[0,1],[0,1]]],
                targets=[[1,0]],notes="Invented test fixture only")
    p.write_text(json.dumps(data))
    assert measurement(p)["evidence_kind"] == "USER_SUPPLIED_UNVERIFIED"
    data["state_labels"]=["A","A"]
    p.write_text(json.dumps(data))
    with pytest.raises(ValueError):
        measurement(p)

def test_reject_claimed_verified(tmp_path):
    p = tmp_path/"m.json"
    p.write_text(json.dumps(dict(schema_version=1,evidence_kind="VERIFIED_PHYSICAL")))
    with pytest.raises(ValueError):
        measurement(p)

@pytest.mark.parametrize("bad", [True, "no", -1, float("inf")])
def test_invalid_noise_floor(bad):
    with pytest.raises(ValueError):
        analyze_states([[0,0],[0,0]], [[[1,0],[1,0]],[[0,1],[0,1]]], [[1,0]], noise_floor=bad)

def test_reject_extreme_values():
    with pytest.raises(ValueError):
        bounded_model([[1e100]], [0], [1], [1])

def test_comparison_budget(monkeypatch):
    import optics
    monkeypatch.setattr(optics, "MAX_COMPARISON_WORK", 3)
    with pytest.raises(ValueError, match="work limit"):
        analyze_states([[0,0],[0,0]], [[[1,0],[1,0]],[[0,1],[0,1]]], [[1,0]])
