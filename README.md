# Mobile Touchpad Controller

Turn your Android phone into a high-precision wireless mouse, keyboard, media remote, and presentation clicker for Windows, macOS, or Linux.

---

## 🌟 Features

### 📱 Native Android Mobile App (Java)
- **Fluid Touchpad Surface**: Single-finger cursor glide, tap to click, double-tap to double click, double-tap and hold to drag & drop.
- **Two-Finger & Virtual Scrolling**: Natural 2-finger multi-touch scrolling (vertical & horizontal) + tactile side scroll strip.
- **Mouse Buttons Bar**: Dedicated Left, Middle, and Right click buttons + **Click & Lock** drag toggle.
- **Remote Keyboard & Typing**:
  - Live typing text box that synchronizes keystrokes instantly to your PC.
  - Special modifier keys: `Esc`, `Tab`, `Win ⊞`, `Ctrl`, `Alt`, `Shift`, `Backspace`, `Del`, `Arrows (▲ ▼ ◄ ►)`.
  - Quick shortcuts: `Ctrl+C`, `Ctrl+V`, `Ctrl+Z`, `Ctrl+A`, `Alt+F4`.
- **Media Remote Control**: Volume Up / Down / Mute, Play/Pause, Next / Prev Track, and Stop.
- **Presentation Clicker**: Large Next / Prev slide buttons, Slideshow Start (`F5`), Exit (`Esc`), Black screen (`B`), and built-in Presentation Stopwatch.
- **Auto-Discovery & Quick Connect**: Scans your local Wi-Fi network to find and pair with your PC automatically, or connect with IP & 4-digit PIN.

### 💻 Desktop Companion Server (Node.js)
- **Sub-Millisecond Native Windows Driver**: Win32 SendInput integration for 0ms lag cursor movement, clicking, drag & drop, scrolling, and keyboard typing.
- **Live Web Dashboard & QR Pairing**: Open `http://<your-pc-ip>:8765` in any browser to see connected mobile devices, live event streaming, and dynamic QR Code for instant scan-to-connect.
- **UDP Network Broadcast**: Automatically broadcasts availability across local Wi-Fi.
- **Security PIN**: 4-digit pairing code to prevent unauthorized connections on public/shared networks.

---

## 📂 Project Structure

```text
mobile-touchpad-controller/
├── android/                         # Native Android Mobile App (Java)
│   ├── app/
│   │   ├── src/main/
│   │   │   ├── AndroidManifest.xml
│   │   │   ├── java/com/touchpad/controller/
│   │   │   │   ├── MainActivity.java             # Main host activity with bottom navigation
│   │   │   │   ├── TouchpadFragment.java         # Touchpad & mouse buttons
│   │   │   │   ├── KeyboardFragment.java         # Keyboard typing & modifier keys
│   │   │   │   ├── MediaFragment.java            # Media playback & volume remote
│   │   │   │   ├── PresentationFragment.java     # Slideshow remote & presentation timer
│   │   │   │   ├── ConnectDialog.java            # Auto-discovery & manual connection dialog
│   │   │   │   ├── SettingsActivity.java         # Preferences & customizations
│   │   │   │   ├── views/
│   │   │   │   │   ├── TouchpadSurfaceView.java  # Multi-touch gesture canvas
│   │   │   │   │   └── VirtualScrollWheelView.java # Tactile scroll wheel strip
│   │   │   │   ├── network/
│   │   │   │   │   ├── WebSocketManager.java     # Ultra low-latency WebSocket client
│   │   │   │   │   └── NetworkDiscovery.java     # UDP broadcast & subnet scanner
│   │   │   │   ├── engine/
│   │   │   │   │   ├── MotionProcessor.java      # Sensitivity, acceleration & scroll math
│   │   │   │   │   └── HapticFeedbackHelper.java # Tactile vibration feedback
│   │   │   │   └── model/                        # JSON event packet models
│   │   │   └── res/                              # Layouts, drawables, themes, and icons
│   │   └── build.gradle
│   ├── build.gradle
│   └── settings.gradle
├── desktop/                         # Desktop Companion Server (Node.js)
│   ├── src/
│   │   ├── server.js                # WebSocket + HTTP + UDP discovery server
│   │   ├── robot/
│   │   │   └── windows.js           # Native Win32 SendInput C# worker (<1ms latency)
│   │   └── public/                  # Web Dashboard GUI (QR Code, live monitor)
│   └── package.json
├── start-server.bat                 # 1-Click launcher for Desktop Companion Server
├── build-android.bat                # 1-Click APK build script
└── README.md
```

---

## 🚀 Quick Start

### Step 1: Start the Desktop Server on your PC

Double-click `start-server.bat` or run:

```bash
cd desktop
npm install
npm start
```

Your terminal will display:
```text
======================================================
   🚀 MOBILE TOUCHPAD CONTROLLER — DESKTOP SERVER
======================================================
💻 Host Computer: My-Laptop
🌐 Primary IP:    192.168.1.15
🔌 Port:          8765
🔑 Pairing PIN:   4821
📊 Web Dashboard: http://192.168.1.15:8765
======================================================
```

### Step 2: Open or Build the Android App

1. Open the `android` folder in **Android Studio**.
2. Click **Run ▶** to install onto your connected phone or emulator.
3. In the app, tap **Connect** at the top:
   - Tap **Scan Network** to automatically detect your PC on Wi-Fi, or
   - Enter your PC's IP address and Port (`8765`), then tap **Connect**.

---

## 🕹️ Gestures & Controls

| Gesture | Action |
|---------|--------|
| **1-Finger Drag** | Smooth cursor movement (with sensitivity & acceleration) |
| **1-Finger Tap** | Left Click |
| **Double Tap** | Double Click |
| **Double Tap + Hold + Drag** | Drag & Drop / Selection |
| **2-Finger Drag** | Vertical & Horizontal Scroll |
| **3-Finger Tap** | Middle Click |
| **Click & Lock** | Locks left button down for easy 1-finger dragging |
| **Right Side Strip** | Virtual Scroll Wheel |

---

## 📄 License

MIT
