import React from 'react';
import { Accessibility, HeartHandshake, Mic, ShieldCheck, Users } from 'lucide-react';

interface AboutPanelProps {
  onNavigateAndroid: () => void;
}

export const AboutPanel: React.FC<AboutPanelProps> = ({ onNavigateAndroid }) => {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '1.25rem' }}>
      <section className="card hero-card" aria-labelledby="about-heading">
        <div className="hero-grid">
          <div>
            <span className="eyebrow-badge">About GOPAL</span>
            <h2 id="about-heading" style={{ fontSize: '1.65rem', marginTop: '0.5rem' }}>
              Empowering Elderly & Differently-Abled Lives Through Voice
            </h2>
            <p className="lead-text">
              <strong>GOPAL (Guardian Offline Private Access Layer)</strong> is a voice-first Android companion built so elderly people and people with disabilities can navigate apps, call loved ones, send WhatsApp messages, manage medicines, and stay safe — simply by speaking.
            </p>
            <div className="creator-banner" role="note" aria-label="Project Creators">
              <Users size={20} aria-hidden="true" />
              <span>
                This web companion is created by <strong>Anisha Chakraborty</strong> and{' '}
                <strong>Ayan Chatterjee</strong>.
              </span>
            </div>
          </div>
          <div className="hero-media">
            <img
              src="/images/problem-solution.jpg"
              alt="Elderly person comfortably using voice commands on a smartphone to connect with family and manage reminders"
              className="feature-image"
            />
          </div>
        </div>
      </section>

      <div className="grid-2">
        <section className="card" aria-labelledby="problem-heading">
          <div className="section-icon-title">
            <Accessibility size={22} aria-hidden="true" />
            <h3 id="problem-heading" style={{ margin: 0 }}>
              The Problem We Are Solving
            </h3>
          </div>
          <p className="card-subtitle" style={{ marginTop: '0.5rem' }}>
            Modern smartphones are designed for fast taps and tiny visual menus, leaving millions behind:
          </p>
          <ul className="clean-list">
            <li>
              <strong>Complex App Navigation:</strong> Multi-step menus, small icons, and frequent UI changes make everyday apps overwhelming for seniors.
            </li>
            <li>
              <strong>Visual & Motor Barriers:</strong> Low vision, tremors, or physical disabilities make typing messages and dialing numbers frustrating or impossible.
            </li>
            <li>
              <strong>Language & Literacy Gaps:</strong> Many elderly users are comfortable speaking English, Hindi, or Bengali naturally, not typing in rigid interfaces.
            </li>
            <li>
              <strong>Medication & Emergency Risks:</strong> Reading tiny medicine strips, remembering dosages, or reaching family quickly in an emergency is difficult.
            </li>
          </ul>
        </section>

        <section className="card" aria-labelledby="solution-heading">
          <div className="section-icon-title">
            <HeartHandshake size={22} aria-hidden="true" />
            <h3 id="solution-heading" style={{ margin: 0 }}>
              Our Solution: GOPAL
            </h3>
          </div>
          <p className="card-subtitle" style={{ marginTop: '0.5rem' }}>
            A calm, voice-first, privacy-respecting layer over Android — paired with this global web companion:
          </p>
          <ul className="clean-list">
            <li>
              <strong><Mic size={15} aria-hidden="true" /> Wake & Speak Naturally:</strong> Say <em>“Gopal”</em> on Android to call family by relationship (<em>“Call my son”</em>), read/send WhatsApp messages, or open apps hands-free.
            </li>
            <li>
              <strong><ShieldCheck size={15} aria-hidden="true" /> Offline-First & Private:</strong> Essential voice commands, reminders, and local contacts work without continuous internet or cloud surveillance.
            </li>
            <li>
              <strong>Spoken Everything:</strong> Reminders, medicine labels, notifications, battery alerts, and screen text are read aloud clearly.
            </li>
            <li>
              <strong>Global Web Companion:</strong> Provides instant browser access to voice navigation, WhatsApp handoff, emergency contacts, medicine OCR, and Android APK information.
            </li>
          </ul>
          <div style={{ marginTop: '1rem' }}>
            <button type="button" className="btn btn-primary" onClick={onNavigateAndroid}>
              Explore All 82 Android APK Features
            </button>
          </div>
        </section>
      </div>
    </div>
  );
};
