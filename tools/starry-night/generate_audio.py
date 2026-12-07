"""Deterministic original Starry Night sound design; no recorded/copyrighted source audio.

Requires numpy, scipy, soundfile (libsndfile Vorbis). Run from any directory.
python tools/starry-night/generate_audio.py         # synthesize and verify
python tools/starry-night/generate_audio.py --verify  # decode existing assets only

Six cues start at game ticks 0/24/56/90/120/150. Idle starts at 160.
Every one-shot uses short de-click fades; the idle is synthesized as a 12-second
periodic signal (both oscillators and spectral noise), with a 20ms breath at its seam.
Output is 48 kHz stereo Vorbis and peak/RMS/4x-oversampled true-peak evidence.
"""
from pathlib import Path
import argparse
import json
import numpy as np
from scipy import signal
import soundfile as sf

RATE = 48000
ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'src/main/resources/assets/vangogh/sounds/starry'
LENGTHS = dict(brush=1.8, inhale=2.0, crack=2.1, village=2.5,
               galaxy=2.7, settle=2.0, idle=12.0, exit=1.4)
RNG = np.random.default_rng(11420261207)


def fade(x, attack=.025, release=.22):
    x = np.array(x, dtype=np.float64, copy=True)
    a, r = min(len(x), int(attack*RATE)), min(len(x), int(release*RATE))
    x[:a] *= np.sin(np.linspace(0, np.pi/2, a))**2
    x[-r:] *= np.sin(np.linspace(np.pi/2, 0, r))**2
    return x


def noise(n, lo, hi):
    raw = RNG.normal(size=n)
    sos = signal.butter(3, [lo, hi], 'bandpass', fs=RATE, output='sos')
    x = signal.sosfilt(sos, raw)
    return x / max(np.std(x), 1e-8)


def bell(t, freq, decay=1.3):
    # Inharmonic, soft metal/oil-glass overtone stack, not a sampled instrument.
    return sum(amp*np.sin(2*np.pi*freq*ratio*t)*np.exp(-t/(decay/(1+i*.6)))
               for i, (ratio, amp) in enumerate([(1, 1), (2.01, .28), (2.76, .11), (4.02, .055)]))


def stereo(x, width=.16, loop=False):
    # Tiny diffuse reflections widen UI-relative sound; no positional attenuation.
    n = len(x)
    left, right = x.copy(), x.copy()
    for delay, gain in [(1031, .17), (2257, .11), (3917, .065)]:
        if loop:
            l, r = np.roll(x, delay), np.roll(x, delay+137)
        else:
            l, r = np.zeros(n), np.zeros(n)
            l[delay:] = x[:-delay]
            r[delay+137:] = x[:-delay-137]
        left += l * gain * (1+width)
        right += r * gain * (1-width)
    return np.column_stack([left, right])


def synth(name, seconds):
    t = np.arange(round(seconds*RATE))/RATE
    n = len(t)
    if name == 'brush':
        movement = (.40+.60*np.sin(np.pi*t/seconds)**2)
        bristles = noise(n, 180, 3600)*movement*(.5+.5*np.sin(2*np.pi*13*t)**2)
        x = .20*bristles + .13*np.sin(2*np.pi*97*t)*np.exp(-t*1.8)
    elif name == 'inhale':
        freq = 112-65*(t/seconds)**.7
        bass = np.sin(2*np.pi*np.cumsum(freq)/RATE)
        envelope = np.sin(np.pi*t/seconds)**.75
        x = (.40*bass + .15*noise(n, 70, 950))*envelope
    elif name == 'crack':
        x = .12*noise(n, 180, 2400)*np.exp(-t*2)
        for start, amplitude in [(0, .72), (.12, .44), (.31, .25), (.52, .14)]:
            k = int(start*RATE)
            q = t[:n-k]
            rip = .5*noise(n-k, 500, 5200)*np.exp(-q*20)
            rip += np.sin(2*np.pi*(170*q-34*q*q))*np.exp(-q*6)
            x[k:] += amplitude*fade(rip, .009, .08)
        x += .08*bell(t, 293.665, 1.4)
    elif name == 'village':
        x = .055*noise(n, 100, 1100)*np.sin(np.pi*t/seconds)
        x += .23*bell(t, 293.665, 1.4)
        k = int(.32*RATE)
        x[k:] += .09*bell(t[:-k], 440, 1.3)
        # Distant small wind ripples beneath the village/church rise.
        x += .02*np.sin(2*np.pi*196*t)*np.sin(np.pi*t/seconds)**2
    elif name == 'galaxy':
        x = .055*noise(n, 900, 6000)*np.sin(np.pi*t/seconds)**2
        for i, freq in enumerate([293.665, 440, 587.33, 659.255, 880, 1174.66]):
            k = int(i*.17*RATE)
            x[k:] += .17*fade(bell(t[:n-k], freq, 1.6), .022, .22)
        x += .07*np.sin(2*np.pi*(130*t+39*t*t))*np.sin(np.pi*t/seconds)
    elif name == 'settle':
        env = np.sin(np.pi*t/seconds)**.55
        x = env*sum(amp*np.sin(2*np.pi*freq*t) for freq, amp in
                    [(73.416, .18), (146.832, .17), (220, .10), (293.665, .08), (440, .035)])
        x += .04*noise(n, 150, 1000)*env
    elif name == 'exit':
        env = np.sin(np.pi*t/seconds)**1.1
        x = .18*signal.chirp(t, 260, seconds, 85, method='quadratic')*env
        x += .12*noise(n, 200, 1500)*env
    else:
        # All frequencies and modulation periods use integer cycles per loop.
        freqs = np.fft.rfftfreq(n, 1/RATE)
        spectrum = RNG.normal(size=len(freqs)) + 1j*RNG.normal(size=len(freqs))
        spectrum *= np.exp(-((freqs-360)/380)**2)
        spectrum[(freqs < 60) | (freqs > 1800)] = 0
        wind = np.fft.irfft(spectrum, n=n)
        wind /= np.std(wind)
        x = .025*wind*(.8+.2*np.sin(2*np.pi*t/seconds))
        for freq, amp, mod in [(73.416, .085, 1), (146.832, .065, 2),
                               (220, .035, 3), (293.665, .025, 1), (440, .013, 2)]:
            f = round(freq*seconds)/seconds
            x += amp*np.sin(2*np.pi*f*t)*(.82+.18*np.cos(2*np.pi*mod*t/seconds))
    if name != 'idle':
        x = fade(x, .018 if name == 'crack' else .055, .28)
    else:
        # Vorbis' first block is not decoded with its preceding circular context.
        # A 20ms breath suppresses that tiny boundary transient on every loop.
        x = fade(x, .020, .020)
    x -= x.mean()
    y = stereo(x, loop=name == 'idle')
    if name == 'idle':
        y[:, 0] = fade(y[:, 0], .020, .020)
        y[:, 1] = fade(y[:, 1], .020, .020)
    # Keep a quiet ambient bed; one-shots use 0.68 peak before in-game gain.
    target = .26 if name == 'idle' else .68
    y *= target/np.max(np.abs(y))
    return y.astype(np.float32)


def verify():
    report = {}
    for name, duration in LENGTHS.items():
        data, rate = sf.read(OUT / f'{name}.ogg', dtype='float64', always_2d=True)
        peak = float(np.max(np.abs(data)))
        true_peak = float(np.max(np.abs(signal.resample_poly(data, 4, 1, axis=0))))
        rms = float(np.sqrt(np.mean(data*data)))
        assert rate == RATE and data.shape == (round(duration*RATE), 2), name
        assert np.isfinite(data).all() and peak < .95 and true_peak < 1, name
        assert abs(data.mean()) < .003 and rms > .005, name
        seam = float(np.max(np.abs(data[0]-data[-1])))
        if name == 'idle':
            assert seam < .005, f'idle seam {seam}'
        else:
            assert max(abs(data[0]).max(), abs(data[-1]).max()) < .015, name
        report[name] = dict(seconds=len(data)/rate, channels=data.shape[1],
            sample_rate=rate, peak=round(peak, 6), true_peak_4x=round(true_peak, 6),
            rms_dbfs=round(20*np.log10(rms), 2), seam_delta=round(seam, 6),
            bytes=(OUT / f'{name}.ogg').stat().st_size)
    print(json.dumps(report, indent=2))


def main():
    args = argparse.ArgumentParser()
    args.add_argument('--verify', action='store_true')
    opt = args.parse_args()
    if not opt.verify:
        OUT.mkdir(parents=True, exist_ok=True)
        for name, seconds in LENGTHS.items():
            sf.write(OUT / f'{name}.ogg', synth(name, seconds), RATE, format='OGG', subtype='VORBIS')
        sounds_path = OUT.parents[1] / 'sounds.json'
        manifest = json.loads(sounds_path.read_text('utf-8')) if sounds_path.exists() else {}
        for name in LENGTHS:
            manifest[f'starry.{name}'] = dict(sounds=[dict(name=f'vangogh:starry/{name}',
                                                         stream=name == 'idle', preload=name != 'idle')])
        sounds_path.write_text(json.dumps(manifest, indent=2)+'\n', encoding='utf-8')
    verify()


if __name__ == '__main__':
    main()
