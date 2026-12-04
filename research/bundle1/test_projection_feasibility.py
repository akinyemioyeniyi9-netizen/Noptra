"""Fixed-pattern scalar illumination is not spatial image modulation."""
import numpy as np

def test_geometry():
    width=14*2.54*16/np.sqrt(16**2+9**2)
    height=14*2.54*9/np.sqrt(16**2+9**2)
    assert abs(width-30.99)<.05
    assert abs(height-17.43)<.05
    assert 2*np.arctan(width/40)>2*np.arctan(width/100)

def test_scalar_pattern_rank():
    # Hypothesis: fixed device, wall and optics, one globally controlled intensity.
    # These are synthetic vectors, not measured phone photometry.
    pattern=np.array([.1,.4,.8,.5,.2])
    commands=np.linspace(0,1,12)
    images=commands[:,None]*pattern[None,:]
    assert np.linalg.matrix_rank(images)==1
    targets=np.array([[1,0,1,0,1],[0,1,0,1,0]])
    assert np.linalg.matrix_rank(targets)==2
    for target in targets:
        scalar=np.clip(target@pattern/(pattern@pattern),0,1)
        assert np.linalg.norm(target-scalar*pattern)>0.5
