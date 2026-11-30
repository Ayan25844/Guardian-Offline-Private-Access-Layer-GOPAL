import React, { useState } from 'react';
import { Mail, MessageCircle, Phone, Plus, Star, Trash2, UserPlus } from 'lucide-react';
import { buildEmailUrl, buildPhoneUrl, buildWhatsAppUrl } from '../services/quickActions';
import type { Contact } from '../types';

interface ContactsPanelProps {
  contacts: Contact[];
  onSave: (contact: Contact) => Promise<void>;
  onDelete: (id: string) => Promise<void>;
}

export const ContactsPanel: React.FC<ContactsPanelProps> = ({ contacts, onSave, onDelete }) => {
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [email, setEmail] = useState('');
  const [relationship, setRelationship] = useState('');
  const [isFavorite, setIsFavorite] = useState(false);
  const [search, setSearch] = useState('');
  const [error, setError] = useState('');

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim() || !phone.trim()) {
      setError('Name and phone number are required.');
      return;
    }
    setError('');
    const now = new Date().toISOString();
    await onSave({
      id: crypto.randomUUID(),
      name: name.trim(),
      phone: phone.trim(),
      email: email.trim() || undefined,
      relationship: relationship.trim() || undefined,
      isFavorite,
      createdAt: now,
      updatedAt: now,
    });
    setName('');
    setPhone('');
    setEmail('');
    setRelationship('');
    setIsFavorite(false);
  };

  const filtered = contacts.filter((c) => {
    const q = search.trim().toLowerCase();
    if (!q) return true;
    return (
      c.name.toLowerCase().includes(q) ||
      c.phone.toLowerCase().includes(q) ||
      (c.relationship ?? '').toLowerCase().includes(q)
    );
  });

  return (
    <section className="card" aria-labelledby="contacts-heading">
      <h2 id="contacts-heading">Local Contacts (IndexedDB)</h2>
      <p className="card-subtitle">
        Stored privately in your browser only. Independent from your Android phone’s contacts.
      </p>

      <form onSubmit={handleSubmit} className="form-grid" aria-label="Add contact">
        <div className="field">
          <label htmlFor="contact-name">Name *</label>
          <input
            id="contact-name"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="e.g. Dr. Sharma or Mom"
            required
          />
        </div>
        <div className="field">
          <label htmlFor="contact-phone">Phone *</label>
          <input
            id="contact-phone"
            type="tel"
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
            placeholder="+91 98765 43210"
            required
          />
        </div>
        <div className="field">
          <label htmlFor="contact-email">Email</label>
          <input
            id="contact-email"
            type="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="optional@example.com"
          />
        </div>
        <div className="field">
          <label htmlFor="contact-rel">Relationship / Role</label>
          <input
            id="contact-rel"
            value={relationship}
            onChange={(e) => setRelationship(e.target.value)}
            placeholder="Family, Doctor, Pharmacy"
          />
        </div>
        <div className="field" style={{ justifyContent: 'flex-end' }}>
          <label style={{ display: 'flex', alignItems: 'center', gap: '0.4rem', cursor: 'pointer' }}>
            <input
              type="checkbox"
              checked={isFavorite}
              onChange={(e) => setIsFavorite(e.target.checked)}
              style={{ minHeight: 'auto', width: '18px', height: '18px' }}
            />
            Priority / Emergency Contact
          </label>
        </div>
        <div className="field" style={{ justifyContent: 'flex-end' }}>
          <button type="submit" className="btn btn-primary">
            <UserPlus size={18} aria-hidden="true" />
            Add Contact
          </button>
        </div>
      </form>

      {error && (
        <p role="alert" style={{ color: 'var(--danger)', fontWeight: 600 }}>
          {error}
        </p>
      )}

      <div className="field" style={{ marginTop: '1rem' }}>
        <label htmlFor="contact-search">Search Contacts</label>
        <input
          id="contact-search"
          type="search"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          placeholder="Filter by name, phone, or role..."
        />
      </div>

      <div className="list-stack" role="list" aria-label="Saved contacts">
        {filtered.length === 0 ? (
          <p style={{ color: 'var(--text-secondary)' }}>
            No contacts saved yet. Add your first contact above.
          </p>
        ) : (
          filtered.map((contact) => (
            <div key={contact.id} className="item-row" role="listitem">
              <div>
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.4rem', fontWeight: 700 }}>
                  {contact.isFavorite && <Star size={16} aria-label="Priority contact" />}
                  <span>{contact.name}</span>
                  {contact.relationship && (
                    <span className="status-pill">{contact.relationship}</span>
                  )}
                </div>
                <div style={{ color: 'var(--text-secondary)', fontSize: '0.9rem' }}>
                  {contact.phone}
                  {contact.email ? ` • ${contact.email}` : ''}
                </div>
              </div>
              <div className="item-actions">
                <a className="btn btn-sm" href={buildPhoneUrl(contact.phone)}>
                  <Phone size={15} aria-hidden="true" />
                  Call
                </a>
                <a
                  className="btn btn-sm"
                  href={buildWhatsAppUrl(contact.phone)}
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  <MessageCircle size={15} aria-hidden="true" />
                  WhatsApp
                </a>
                {contact.email && (
                  <a className="btn btn-sm" href={buildEmailUrl(contact.email)}>
                    <Mail size={15} aria-hidden="true" />
                    Email
                  </a>
                )}
                <button
                  type="button"
                  className="btn btn-sm"
                  onClick={() =>
                    onSave({
                      ...contact,
                      isFavorite: !contact.isFavorite,
                      updatedAt: new Date().toISOString(),
                    })
                  }
                  aria-label={contact.isFavorite ? 'Remove priority' : 'Mark as priority'}
                >
                  <Plus size={15} aria-hidden="true" />
                  {contact.isFavorite ? 'Unpin' : 'Pin'}
                </button>
                <button
                  type="button"
                  className="btn btn-sm btn-danger"
                  onClick={() => onDelete(contact.id)}
                  aria-label={`Delete ${contact.name}`}
                >
                  <Trash2 size={15} aria-hidden="true" />
                </button>
              </div>
            </div>
          ))
        )}
      </div>
    </section>
  );
};
