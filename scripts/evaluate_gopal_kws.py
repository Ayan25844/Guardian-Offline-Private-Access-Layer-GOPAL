#!/usr/bin/env python3
"""
Repeatable offline evaluation harness for GOPAL single-word "Gopal" wake detection.

Validates:
  1) Exact token vocabulary compatibility of app/src/main/assets/sherpa-onnx-kws/keywords.txt.
  2) Dual offline standby detection (GigaSpeech 3.3M KWS + Kroko Zipformer2 standby verifier)
     over a directory of 16 kHz mono PCM16 .wav clips (prefix pos_*.wav vs neg_*.wav).

Usage:
  python scripts/evaluate_gopal_kws.py --wav-dir path/to/wavs [--sherpa-pkg-dir path/to/site-packages]
"""

import argparse
import glob
import os
import re
import sys
import time
import wave


def match_gopal_text(text: str) -> bool:
    norm = re.sub(r"[^a-z0-9\s']", " ", text.lower())
    norm = re.sub(r"\s+", " ", norm).strip()
    words = norm.split()
    for i, w in enumerate(words):
        if w in ("gopal", "gopall", "gopaul", "gopoll", "gopul"):
            return True
        if w in ("go", "goal") and i + 1 < len(words) and words[i + 1] in ("pal", "paul", "poll"):
            return True
    return False


def validate_keywords_file(kws_dir: str) -> None:
    with open(os.path.join(kws_dir, "tokens.txt"), encoding="utf-8") as f:
        valid = {line.strip().split()[0] for line in f if line.strip()}
    with open(os.path.join(kws_dir, "keywords.txt"), encoding="utf-8") as f:
        lines = [line.strip() for line in f if line.strip()]
    assert lines, "keywords.txt must not be empty"
    for line in lines:
        toks = [t for t in line.split() if not t.startswith(("@", ":", "#"))]
        missing = [t for t in toks if t not in valid]
        assert not missing, f"Missing tokens in '{line}': {missing}"
    print(f"Verified {len(lines)} keyword entries against {len(valid)} tokens.")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--wav-dir", required=True, help="Directory with pos_*.wav and neg_*.wav (16kHz PCM16)")
    parser.add_argument("--sherpa-pkg-dir", default="", help="Optional directory containing sherpa_onnx")
    args = parser.parse_args()

    if args.sherpa_pkg_dir:
        sys.path.insert(0, args.sherpa_pkg_dir)

    import numpy as np
    import sherpa_onnx

    repo_root = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
    kws_dir = os.path.join(repo_root, "app", "src", "main", "assets", "sherpa-onnx-kws")
    asr_dir = os.path.join(repo_root, "app", "src", "main", "assets", "sherpa-onnx-asr")
    validate_keywords_file(kws_dir)

    kws = sherpa_onnx.KeywordSpotter(
        tokens=os.path.join(kws_dir, "tokens.txt"),
        encoder=os.path.join(kws_dir, "encoder-epoch-12-avg-2-chunk-16-left-64.onnx"),
        decoder=os.path.join(kws_dir, "decoder-epoch-12-avg-2-chunk-16-left-64.onnx"),
        joiner=os.path.join(kws_dir, "joiner-epoch-12-avg-2-chunk-16-left-64.onnx"),
        num_threads=2,
        max_active_paths=12,
        keywords_file=os.path.join(kws_dir, "keywords.txt"),
        keywords_score=1.0,
        keywords_threshold=0.18,
        num_trailing_blanks=1,
    )
    rec = sherpa_onnx.OnlineRecognizer.from_transducer(
        tokens=os.path.join(asr_dir, "tokens.txt"),
        encoder=os.path.join(asr_dir, "encoder.onnx"),
        decoder=os.path.join(asr_dir, "decoder.onnx"),
        joiner=os.path.join(asr_dir, "joiner.onnx"),
        num_threads=2,
        decoding_method="modified_beam_search",
        max_active_paths=4,
        model_type="zipformer2",
    )

    wavs = sorted(glob.glob(os.path.join(args.wav_dir, "*.wav")))
    pos_hit, pos_tot, neg_fp, neg_tot = 0, 0, 0, 0
    total_sec, total_time = 0.0, 0.0

    for path in wavs:
        name = os.path.basename(path)
        if not (name.startswith("pos_") or name.startswith("neg_")):
            continue
        with wave.open(path, "rb") as wf:
            assert wf.getframerate() == 16000 and wf.getnchannels() == 1
            pcm = np.frombuffer(wf.readframes(wf.getnframes()), dtype=np.int16)
        samples = np.concatenate([pcm.astype(np.float32) / 32768.0, np.zeros(9600, dtype=np.float32)])
        total_sec += len(samples) / 16000.0

        t0 = time.perf_counter()
        ks = kws.create_stream()
        rs = rec.create_stream()
        giga_hit = False
        for i in range(0, len(samples), 1600):
            chunk = samples[i : i + 1600]
            ks.accept_waveform(16000, chunk)
            while kws.is_ready(ks):
                kws.decode_stream(ks)
                if kws.get_result(ks).strip():
                    giga_hit = True
                    kws.reset_stream(ks)
            rs.accept_waveform(16000, chunk)
            while rec.is_ready(rs):
                rec.decode_stream(rs)
        rs.input_finished()
        while rec.is_ready(rs):
            rec.decode_stream(rs)
        total_time += time.perf_counter() - t0
        kroko_text = rec.get_result(rs).strip()
        detected = giga_hit or match_gopal_text(kroko_text)

        if name.startswith("pos_"):
            pos_tot += 1
            if detected:
                pos_hit += 1
            print(f"[POS] {name:30s} giga={str(giga_hit):5s} kroko='{kroko_text}' -> {'HIT' if detected else 'MISS'}")
        else:
            neg_tot += 1
            if detected:
                neg_fp += 1
            print(f"[NEG] {name:30s} giga={str(giga_hit):5s} kroko='{kroko_text}' -> {'FP' if detected else 'OK'}")

    print(f"Summary: POS={pos_hit}/{pos_tot}, NEG_FP={neg_fp}/{neg_tot}, RTF={total_time/max(total_sec,1e-6):.4f}")
    return 0 if pos_hit == pos_tot and neg_fp == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
