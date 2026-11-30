export interface AndroidFeatureItem {
  number: number;
  title: string;
  description: string;
}

export interface AndroidFeatureCategory {
  id: string;
  title: string;
  items: AndroidFeatureItem[];
}

export const ANDROID_APK_FEATURES: AndroidFeatureCategory[] = [
  {
    id: 'voice-assistant',
    title: 'Voice Assistant & Interaction',
    items: [
      { number: 1, title: 'Voice Assistant and Interaction', description: 'Core hands-free conversational interface designed for elderly and differently-abled users.' },
      { number: 2, title: 'Wake Word Activation ("Gopal")', description: 'Activates the assistant immediately when the user says "Gopal".' },
      { number: 3, title: 'Voice Command Recognition', description: 'Understands spoken instructions and converts them into actionable phone commands.' },
      { number: 4, title: 'Voice Responses (Text-to-Speech)', description: 'Speaks responses aloud instead of requiring users to read small screen text.' },
      { number: 5, title: 'Multilingual Voice Support', description: 'Supports English, Hindi, and Bengali voice interaction experiences.' },
      { number: 6, title: 'Code-Switching Support', description: 'Handles natural combinations of Hindi-English and Bengali-English speech.' },
      { number: 7, title: 'Automatic Language Handling', description: 'Adapts language processing automatically to the user’s spoken language.' },
      { number: 8, title: 'Single-Command Interaction Lifecycle', description: 'Listens to one command, executes it, speaks back, and returns to standby.' },
      { number: 9, title: 'Contextual Clarification', description: 'Asks a short follow-up question when essential information is missing or ambiguous.' },
      { number: 10, title: 'Hybrid AI Intelligence', description: 'Combines deterministic local command processing with optional cloud-based AI.' },
      { number: 11, title: 'Offline-First Operation', description: 'Keeps supported essential functions available without continuous internet connectivity.' },
    ],
  },
  {
    id: 'calling-contacts',
    title: 'Calling & Contact Management',
    items: [
      { number: 12, title: 'Calling and Contact Management', description: 'Complete voice-first calling and family directory management.' },
      { number: 13, title: 'Voice-Based Calling', description: 'Initiates phone calls directly through spoken instructions.' },
      { number: 14, title: 'Contact Name Recognition', description: 'Identifies saved contacts accurately using spoken names.' },
      { number: 15, title: 'Relationship-Based Calling', description: 'Understands natural commands such as "Call my son".' },
      { number: 16, title: 'Family Members Management', description: 'Maintains a dedicated, easy-to-reach list of family contacts.' },
      { number: 17, title: 'Emergency Contacts Management', description: 'Stores priority emergency contacts for rapid voice access.' },
      { number: 18, title: 'Emergency Services and Organisations', description: 'Maintains quick contacts for emergency services and support organisations.' },
      { number: 19, title: 'Android Contact Import', description: 'Imports existing phone contacts with user permission.' },
      { number: 20, title: 'Manual Contact Addition', description: 'Allows caregivers or users to add contacts manually.' },
      { number: 21, title: 'Multiple Phone Numbers per Contact', description: 'Stores multiple numbers for an individual contact.' },
      { number: 22, title: 'Preferred Number Selection', description: 'Identifies the preferred number when a contact has multiple numbers.' },
      { number: 23, title: 'Ambiguous Contact Confirmation', description: 'Asks the user to confirm when multiple contacts match a request.' },
      { number: 24, title: 'Native Android Calling Integration', description: 'Uses Android calling or dialer functionality according to granted permissions.' },
    ],
  },
  {
    id: 'whatsapp-comms',
    title: 'WhatsApp & Communication Assistance',
    items: [
      { number: 25, title: 'WhatsApp and Communication Assistance', description: 'Hands-free messaging and notification reading for daily connection.' },
      { number: 26, title: 'WhatsApp Message Retrieval', description: 'Retrieves available incoming WhatsApp messages via permitted notification and accessibility mechanisms.' },
      { number: 27, title: 'WhatsApp Message Reading', description: 'Reads retrieved WhatsApp messages aloud clearly.' },
      { number: 28, title: 'Sender Identification', description: 'Identifies and announces who sent an available message.' },
      { number: 29, title: 'Latest Message Retrieval', description: 'Identifies the latest incoming message from a specified contact.' },
      { number: 30, title: 'Conversation Inspection', description: 'Uses permitted visible-screen access to inspect a WhatsApp conversation when needed.' },
      { number: 31, title: 'No-Reply Status Detection', description: 'Reports that someone has not replied only when inspected conversation evidence confirms it.' },
      { number: 32, title: 'Notification Reading', description: 'Reads available notifications from supported applications aloud.' },
      { number: 33, title: 'Screen Text Reading', description: 'Extracts accessible text displayed on the phone screen for spoken playback.' },
    ],
  },
  {
    id: 'reminders-time',
    title: 'Reminders & Time Management',
    items: [
      { number: 34, title: 'Reminders and Time Management', description: 'Reliable spoken scheduling for medicines, appointments, and routines.' },
      { number: 35, title: 'Natural-Language Reminder Creation', description: 'Creates reminders from ordinary spoken instructions.' },
      { number: 36, title: 'Dynamic Time Recognition', description: 'Understands specific times such as 7:45 PM or 8:17 AM.' },
      { number: 37, title: 'Duration-Based Reminders', description: 'Understands instructions such as "Remind me in 40 minutes".' },
      { number: 38, title: 'Date-Based Reminders', description: 'Supports instructions such as "Remind me tomorrow at 8 AM".' },
      { number: 39, title: 'Automatic Android Alarm Scheduling', description: 'Schedules reminders reliably through Android alarm functionality.' },
      { number: 40, title: 'Persistent Reminder Storage', description: 'Saves reminders locally so they survive application restarts.' },
      { number: 41, title: 'Spoken Reminder Alerts', description: 'Announces due reminders through sound and clear speech.' },
      { number: 42, title: 'Snooze Reminder', description: 'Allows users to postpone a reminder effortlessly.' },
      { number: 43, title: 'Mark Reminder as Done', description: 'Allows users to mark a reminder completed by voice or tap.' },
      { number: 44, title: 'Reminder Recovery After Reboot', description: 'Restores scheduled reminders automatically after the phone restarts.' },
      { number: 45, title: 'Time-Zone and Clock Change Handling', description: 'Adjusts reminders when device time or time-zone settings change.' },
      { number: 46, title: 'Ambiguous Reminder Clarification', description: 'Asks for missing or unclear time details instead of guessing.' },
    ],
  },
  {
    id: 'medicine-ocr',
    title: 'Medicine & Prescription Assistance',
    items: [
      { number: 47, title: 'Medicine and Prescription Assistance', description: 'Visual assistance for reading medicine strips and doctor prescriptions.' },
      { number: 48, title: 'Medicine Camera', description: 'Opens the camera for quick medicine-related image capture.' },
      { number: 49, title: 'Medicine Packaging Recognition', description: 'Processes images of medicine strips, bottles, and boxes.' },
      { number: 50, title: 'Prescription Image Capture', description: 'Captures prescription images for text extraction.' },
      { number: 51, title: 'Medicine OCR', description: 'Extracts readable text from medicine packaging.' },
      { number: 52, title: 'Prescription OCR', description: 'Extracts readable text from handwritten or printed prescriptions.' },
      { number: 53, title: 'Medicine Information Extraction', description: 'Identifies medicine names and legible dosage fields.' },
      { number: 54, title: 'Uncertain Text Identification', description: 'Flags unclear or unreadable text instead of inventing details.' },
      { number: 55, title: 'Spoken Medicine Information', description: 'Reads extracted medicine information aloud for easy understanding.' },
    ],
  },
  {
    id: 'battery-safety',
    title: 'Battery & Phone Safety',
    items: [
      { number: 56, title: 'Battery and Phone Safety', description: 'Proactive device safety and quick phone recovery.' },
      { number: 57, title: 'Battery Percentage Monitoring', description: 'Checks and announces the phone’s current battery level.' },
      { number: 58, title: 'Low-Battery Warning', description: 'Notifies the user when the battery reaches 10% or below.' },
      { number: 59, title: 'Repeated Alert Prevention', description: 'Prevents unnecessary repeated low-battery notifications.' },
      { number: 60, title: 'Find-My-Phone Voice Activation', description: 'Allows the user to ask GOPAL to help locate their misplaced phone.' },
      { number: 61, title: 'Find-My-Phone Ringtone', description: 'Plays a clear ringtone or sound to help locate the device.' },
      { number: 62, title: 'Stop Ringtone Command', description: 'Stops the locator sound immediately when the phone is found.' },
      { number: 63, title: 'Emergency Contact Assistance', description: 'Provides rapid voice-based access to emergency contacts.' },
    ],
  },
  {
    id: 'general-assistance',
    title: 'General Smartphone Assistance',
    items: [
      { number: 64, title: 'General Smartphone Assistance', description: 'Everyday utility and guided app handoff.' },
      { number: 65, title: 'Current Time Announcement', description: 'Announces the current time clearly on request.' },
      { number: 66, title: 'Current Date Announcement', description: 'Announces the current date clearly on request.' },
      { number: 67, title: 'Application Handoff', description: 'Opens or hands off tasks to supported Android applications.' },
      { number: 68, title: 'Train Booking Assistance', description: 'Helps users access railway booking through an IRCTC handoff.' },
      { number: 69, title: 'Accessibility Service Integration', description: 'Uses Android accessibility capabilities for permitted screen interaction and text extraction.' },
      { number: 70, title: 'Notification Listener Integration', description: 'Uses Android notification access to retrieve available notification information.' },
    ],
  },
  {
    id: 'future-expansion',
    title: 'Future Android Features & Expansion',
    items: [
      { number: 71, title: 'Future Android Features and Expansion', description: 'Planned roadmap capabilities for deeper independence and caregiver support.' },
      { number: 72, title: 'Advanced Offline AI', description: 'More capable on-device language understanding without cloud dependence.' },
      { number: 73, title: 'Improved Regional Language Support', description: 'Expansion to additional Indian regional languages.' },
      { number: 74, title: 'Personalized Daily Routines', description: 'Supports recurring routines and personalized daily assistance.' },
      { number: 75, title: 'Proactive Assistance', description: 'Provides context-aware reminders and helpful prompts.' },
      { number: 76, title: 'Caregiver Integration', description: 'Allows authorized family members or caregivers to assist with selected tasks.' },
      { number: 77, title: 'Secure Android-Web Synchronization', description: 'Synchronizes selected user data between Android and the web companion with consent.' },
      { number: 78, title: 'Advanced Emergency Workflows', description: 'More comprehensive emergency assistance and alert workflows.' },
      { number: 79, title: 'Wearable Device Integration', description: 'Connects GOPAL with supported wearable health and safety devices.' },
      { number: 80, title: 'Smart-Home Integration', description: 'Controls compatible smart-home devices through simple voice commands.' },
      { number: 81, title: 'Health and Appointment Management', description: 'Supports appointment reminders and accessible health-related information.' },
      { number: 82, title: 'Advanced Railway Assistance', description: 'Expands beyond basic IRCTC handoff into more integrated booking assistance.' },
    ],
  },
];
