import { describe, expect, it } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { App } from '../src/App';

describe('GOPAL Web Companion App', () => {
  it('renders dashboard, About page with creators, and Android APK 82-feature list without active APK link', () => {
    render(<App />);
    expect(screen.getByText('GOPAL Web Companion')).toBeTruthy();

    // Check About page
    fireEvent.click(screen.getByRole('tab', { name: /About/i }));
    expect(screen.getAllByText(/Anisha Chakraborty/i).length).toBeGreaterThanOrEqual(2);
    expect(screen.getAllByText(/Ayan Chatterjee/i).length).toBeGreaterThanOrEqual(2);

    // Check Android APK page
    fireEvent.click(screen.getByRole('tab', { name: /Android APK/i }));
    expect(screen.getByText('Get GOPAL for Android')).toBeTruthy();
    expect(screen.getByText('Android app download coming soon.')).toBeTruthy();
    expect(screen.getByText(/GOPAL Android APK — Complete Feature List \(82\)/i)).toBeTruthy();
    expect(screen.queryByRole('link', { name: /\.apk/i })).toBeNull();
  });
});
