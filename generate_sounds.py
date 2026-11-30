import wave
import math
import struct
import random
import os

RAW_DIR = r"C:\Users\T-GAMER\.gemini\antigravity\scratch\dashx360-android\app\src\main\res\raw"

def write_wav(filename, samples, sample_rate=44100):
    filepath = os.path.join(RAW_DIR, filename)
    with wave.open(filepath, 'w') as wav_file:
        wav_file.setnchannels(1) # mono
        wav_file.setsampwidth(2) # 16-bit
        wav_file.setframerate(sample_rate)
        # normalize
        max_val = max(abs(s) for s in samples) if samples else 1.0
        if max_val == 0:
            max_val = 1.0
        scale = 30000.0 / max_val
        data = bytearray()
        for s in samples:
            val = int(s * scale)
            val = max(-32768, min(32767, val))
            data.extend(struct.pack('<h', val))
        wav_file.writeframes(data)
    print(f"Generated {filename}")

sample_rate = 44100

# 1. blade_slide.wav (metallic swoosh)
samples_blade = []
duration = 0.35
num_samples = int(duration * sample_rate)
random.seed(42)
for i in range(num_samples):
    t = i / sample_rate
    # frequency sweep
    f = 160 + 520 * (t / duration)
    # amplitude envelope: fast attack, rounded decay
    env = math.sin(math.pi * (t / duration)) ** 1.5
    # noise component
    noise = (random.random() * 2 - 1) * 0.35
    sig = math.sin(2 * math.pi * f * t) + 0.4 * math.sin(4 * math.pi * f * t) + noise
    samples_blade.append(sig * env)
write_wav("blade_slide.wav", samples_blade)

# 2. nav_click.wav (short crisp click)
samples_click = []
duration = 0.04
num_samples = int(duration * sample_rate)
for i in range(num_samples):
    t = i / sample_rate
    f = 950 * math.exp(-35 * t)
    env = math.exp(-65 * t)
    sig = math.sin(2 * math.pi * f * t)
    samples_click.append(sig * env)
write_wav("nav_click.wav", samples_click)

# 3. select_chime.wav (bright Xbox 360 chime)
samples_select = []
duration = 0.40
num_samples = int(duration * sample_rate)
for i in range(num_samples):
    t = i / sample_rate
    env1 = math.exp(-12 * t)
    env2 = math.exp(-8 * t)
    # C#6 (1108 Hz) + G#6 (1661 Hz)
    sig = 0.7 * math.sin(2 * math.pi * 1108 * t) * env1 + 0.5 * math.sin(2 * math.pi * 1661 * t) * env2
    samples_select.append(sig)
write_wav("select_chime.wav", samples_select)

# 4. back_whoosh.wav (cancel low thud)
samples_back = []
duration = 0.22
num_samples = int(duration * sample_rate)
for i in range(num_samples):
    t = i / sample_rate
    f = 380 * (1 - 0.7 * (t / duration))
    env = math.exp(-14 * t)
    sig = math.sin(2 * math.pi * f * t) + 0.3 * math.sin(4 * math.pi * f * t)
    samples_back.append(sig * env)
write_wav("back_whoosh.wav", samples_back)

# 5. guide_open.wav (resonant Xbox Guide swell)
samples_guide_open = []
duration = 0.45
num_samples = int(duration * sample_rate)
for i in range(num_samples):
    t = i / sample_rate
    attack = min(1.0, t / 0.08)
    decay = math.exp(-6 * (t - 0.08)) if t > 0.08 else 1.0
    env = attack * decay
    sig = (math.sin(2 * math.pi * 440 * t) + 
           0.6 * math.sin(2 * math.pi * 659.25 * t) + 
           0.3 * math.sin(2 * math.pi * 880 * t))
    samples_guide_open.append(sig * env)
write_wav("guide_open.wav", samples_guide_open)

# 6. guide_close.wav (subtle descending tone)
samples_guide_close = []
duration = 0.25
num_samples = int(duration * sample_rate)
for i in range(num_samples):
    t = i / sample_rate
    f = 520 * (1 - 0.4 * (t / duration))
    env = math.exp(-10 * t)
    sig = math.sin(2 * math.pi * f * t)
    samples_guide_close.append(sig * env)
write_wav("guide_close.wav", samples_guide_close)

# 7. achievement_unlocked.wav (iconic achievement ping)
samples_ach = []
duration = 0.75
num_samples = int(duration * sample_rate)
for i in range(num_samples):
    t = i / sample_rate
    # Dual ascending ping
    if t < 0.12:
        f = 784 # G5
        env = math.exp(-10 * t)
    else:
        t2 = t - 0.12
        f = 1046.5 # C6
        env = math.exp(-5 * t2)
    sig = (math.sin(2 * math.pi * f * t) + 
           0.4 * math.sin(4 * math.pi * f * t) + 
           0.2 * math.sin(6 * math.pi * f * t))
    samples_ach.append(sig * env)
write_wav("achievement_unlocked.wav", samples_ach)

print("All audio files generated successfully!")
