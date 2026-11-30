import React, { useMemo, useState } from 'react';
import { CheckCircle2, Search, Shield, Smartphone } from 'lucide-react';
import { ANDROID_APK_FEATURES } from '../data/androidFeatures';

export const AndroidApkPanel: React.FC = () => {
  const [selectedCategory, setSelectedCategory] = useState<string>('all');
  const [query, setQuery] = useState('');

  const filteredCategories = useMemo(() => {
    const q = query.trim().toLowerCase();
    return ANDROID_APK_FEATURES.filter(
      (cat) => selectedCategory === 'all' || cat.id === selectedCategory
    )
      .map((cat) => ({
        ...cat,
        items: cat.items.filter(
          (item) =>
            !q ||
            item.title.toLowerCase().includes(q) ||
            item.description.toLowerCase().includes(q) ||
            String(item.number) === q
        ),
      }))
      .filter((cat) => cat.items.length > 0);
  }, [selectedCategory, query]);

  const totalCount = ANDROID_APK_FEATURES.reduce((acc, c) => acc + c.items.length, 0);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '1.25rem' }}>
      <section className="card hero-card" aria-labelledby="apk-hero-heading">
        <div className="hero-grid">
          <div>
            <span className="eyebrow-badge">Primary Product • Android Application</span>
            <h2 id="apk-hero-heading" style={{ fontSize: '1.65rem', marginTop: '0.5rem' }}>
              Get GOPAL for Android
            </h2>
            <p className="lead-text">
              The <strong>GOPAL Android APK</strong> is the primary voice-first assistant for elderly and differently-abled users — enabling full phone navigation, calling, WhatsApp reading, medicine scanning, alarms, and emergency safety.
            </p>

            <div className="reserved-box" role="status" aria-live="polite">
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', fontWeight: 700 }}>
                <Smartphone size={20} aria-hidden="true" />
                <span>Android app download coming soon.</span>
              </div>
              <p style={{ margin: '0.4rem 0 0', color: 'var(--text-secondary)', fontSize: '0.92rem' }}>
                This download slot is reserved for the official, verified signed release APK. No development or unverified APK is hosted here.
              </p>
            </div>
          </div>

          <div className="hero-media">
            <img
              src="/images/android-apk-showcase.jpg"
              alt="GOPAL Android application showcase with voice assistant, family call, medicine reminder, and privacy shield"
              className="feature-image"
            />
          </div>
        </div>
      </section>

      <section className="card" aria-labelledby="apk-features-heading">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem' }}>
          <div>
            <h2 id="apk-features-heading">GOPAL Android APK — Complete Feature List ({totalCount})</h2>
            <p className="card-subtitle">
              All planned, active, and roadmap capabilities built for the native GOPAL Android application.
            </p>
          </div>
          <span className="status-pill ok">
            <Shield size={15} aria-hidden="true" />
            Offline-First Architecture
          </span>
        </div>

        <div className="field" style={{ marginBottom: '0.85rem' }}>
          <label htmlFor="apk-feature-search">
            <Search size={15} aria-hidden="true" style={{ verticalAlign: 'middle', marginRight: '0.35rem' }} />
            Search Android Features
          </label>
          <input
            id="apk-feature-search"
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search e.g. WhatsApp, wake word, medicine, battery, IRCTC..."
          />
        </div>

        <div className="chips" role="group" aria-label="Filter by feature category">
          <button
            type="button"
            className={`chip ${selectedCategory === 'all' ? 'chip-active' : ''}`}
            onClick={() => setSelectedCategory('all')}
          >
            All Categories ({totalCount})
          </button>
          {ANDROID_APK_FEATURES.map((cat) => (
            <button
              key={cat.id}
              type="button"
              className={`chip ${selectedCategory === cat.id ? 'chip-active' : ''}`}
              onClick={() => setSelectedCategory(cat.id)}
            >
              {cat.title} ({cat.items.length})
            </button>
          ))}
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: '1.25rem' }}>
          {filteredCategories.length === 0 ? (
            <p style={{ color: 'var(--text-secondary)' }}>No Android features match your search.</p>
          ) : (
            filteredCategories.map((cat) => (
              <div key={cat.id} className="feature-category-block">
                <h3 style={{ margin: '0 0 0.65rem', color: 'var(--accent)' }}>{cat.title}</h3>
                <div className="feature-grid">
                  {cat.items.map((item) => (
                    <article key={item.number} className="feature-item-card">
                      <div style={{ display: 'flex', alignItems: 'flex-start', gap: '0.5rem' }}>
                        <CheckCircle2
                          size={18}
                          aria-hidden="true"
                          style={{ color: 'var(--accent)', flexShrink: 0, marginTop: '3px' }}
                        />
                        <div>
                          <div style={{ fontWeight: 700 }}>
                            {item.number}. {item.title}
                          </div>
                          <p style={{ margin: '0.2rem 0 0', fontSize: '0.88rem', color: 'var(--text-secondary)' }}>
                            {item.description}
                          </p>
                        </div>
                      </div>
                    </article>
                  ))}
                </div>
              </div>
            ))
          )}
        </div>
      </section>
    </div>
  );
};
