import React, { useState } from 'react';
import { createWorker } from 'tesseract.js';
import { BellPlus, FileImage, Loader2, ScanText } from 'lucide-react';
import { tryServerOcr } from '../services/api';
import type { OcrScanResult } from '../types';

interface OcrPanelProps {
  onCreateReminderFromText: (title: string) => void;
}

export const OcrPanel: React.FC<OcrPanelProps> = ({ onCreateReminderFromText }) => {
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [scanning, setScanning] = useState(false);
  const [progress, setProgress] = useState<number>(0);
  const [result, setResult] = useState<OcrScanResult | null>(null);
  const [error, setError] = useState('');

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      setError('Please select a valid image file (PNG, JPG, WebP).');
      return;
    }
    setError('');
    setResult(null);
    setSelectedFile(file);
    setPreviewUrl((prev) => {
      if (prev) URL.revokeObjectURL(prev);
      return URL.createObjectURL(file);
    });
  };

  const runOcr = async () => {
    if (!selectedFile || scanning) return;
    setScanning(true);
    setProgress(5);
    setError('');

    try {
      // Try optional server-side Gemini Vision first if configured
      const serverRes = await tryServerOcr(selectedFile);
      if (serverRes.text) {
        setResult({
          text: serverRes.text,
          engine: 'gemini-vision',
          scannedAt: new Date().toISOString(),
        });
        setScanning(false);
        return;
      }

      // Fall back to browser-based Tesseract OCR (works without API key)
      const worker = await createWorker('eng', 1, {
        logger: (m) => {
          if (m.status === 'recognizing text' && typeof m.progress === 'number') {
            setProgress(Math.round(m.progress * 100));
          }
        },
      });
      const { data } = await worker.recognize(selectedFile);
      await worker.terminate();

      setResult({
        text: data.text.trim() || 'No readable text was detected in this image.',
        engine: 'tesseract-offline',
        confidence: Math.round(data.confidence),
        scannedAt: new Date().toISOString(),
      });
    } catch (err) {
      setError(
        err instanceof Error ? err.message : 'Unable to scan image. Please try a clearer photo.'
      );
    } finally {
      setScanning(false);
    }
  };

  const firstLine = result?.text
    .split('\n')
    .map((l) => l.trim())
    .find((l) => l.length > 2);

  return (
    <section className="card" aria-labelledby="ocr-heading">
      <h2 id="ocr-heading">Medicine & Prescription OCR</h2>
      <p className="card-subtitle">
        Upload or capture a medicine label or prescription photo to extract text. Always confirm dosages with a pharmacist or doctor.
      </p>

      <div className="form-grid" style={{ alignItems: 'end' }}>
        <div className="field">
          <label htmlFor="ocr-file">Choose or Capture Prescription Image</label>
          <input
            id="ocr-file"
            type="file"
            accept="image/*"
            capture="environment"
            onChange={handleFileChange}
          />
        </div>
        <div>
          <button
            type="button"
            className="btn btn-primary"
            onClick={runOcr}
            disabled={!selectedFile || scanning}
          >
            {scanning ? (
              <>
                <Loader2 size={18} aria-hidden="true" />
                Scanning ({progress}%)...
              </>
            ) : (
              <>
                <ScanText size={18} aria-hidden="true" />
                Extract Text
              </>
            )}
          </button>
        </div>
      </div>

      {error && (
        <p role="alert" style={{ color: 'var(--danger)', fontWeight: 600 }}>
          {error}
        </p>
      )}

      <div className="grid-2" style={{ marginTop: '1rem' }}>
        <div
          style={{
            border: '1px solid var(--border)',
            borderRadius: '12px',
            padding: '0.75rem',
            minHeight: '180px',
            display: 'grid',
            placeItems: 'center',
            background: 'var(--bg-page)',
          }}
        >
          {previewUrl ? (
            <img
              src={previewUrl}
              alt="Uploaded prescription preview"
              style={{ maxWidth: '100%', maxHeight: '280px', borderRadius: '8px' }}
            />
          ) : (
            <div style={{ textAlign: 'center', color: 'var(--text-secondary)' }}>
              <FileImage size={32} aria-hidden="true" />
              <p style={{ margin: '0.35rem 0 0' }}>Image preview appears here</p>
            </div>
          )}
        </div>

        <div
          style={{
            border: '1px solid var(--border)',
            borderRadius: '12px',
            padding: '0.85rem',
            background: 'var(--bg-page)',
            display: 'flex',
            flexDirection: 'column',
            gap: '0.65rem',
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <strong>Extracted Text</strong>
            {result && (
              <span className="status-pill ok">
                {result.engine === 'gemini-vision'
                  ? 'Gemini Vision'
                  : `Browser OCR (${result.confidence ?? 0}% conf.)`}
              </span>
            )}
          </div>
          <textarea
            aria-label="Extracted OCR text"
            readOnly
            value={result?.text ?? ''}
            placeholder="Extracted medicine or prescription text will appear here..."
            style={{ flex: 1, minHeight: '150px' }}
          />
          {result && (
            <button
              type="button"
              className="btn"
              onClick={() =>
                onCreateReminderFromText(
                  firstLine ? `Medicine: ${firstLine.slice(0, 60)}` : 'Take prescribed medicine'
                )
              }
            >
              <BellPlus size={18} aria-hidden="true" />
              Create Medicine Reminder
            </button>
          )}
        </div>
      </div>
    </section>
  );
};
