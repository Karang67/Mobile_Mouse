using System;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;

namespace DesktopRobot
{
    class Program
    {
        [StructLayout(LayoutKind.Sequential)]
        struct POINT { public int x; public int y; }

        [StructLayout(LayoutKind.Sequential)]
        struct MOUSEINPUT
        {
            public int dx, dy;
            public uint mouseData, dwFlags, time;
            public UIntPtr dwExtraInfo;
        }

        [StructLayout(LayoutKind.Sequential)]
        struct KEYBDINPUT
        {
            public ushort wVk, wScan;
            public uint dwFlags, time;
            public UIntPtr dwExtraInfo;
        }

        [StructLayout(LayoutKind.Sequential)]
        struct HARDWAREINPUT { public uint uMsg; public ushort wParamL, wParamH; }

        [StructLayout(LayoutKind.Explicit)]
        struct INPUT_UNION
        {
            [FieldOffset(0)] public MOUSEINPUT mi;
            [FieldOffset(0)] public KEYBDINPUT ki;
            [FieldOffset(0)] public HARDWAREINPUT hi;
        }

        [StructLayout(LayoutKind.Sequential)]
        struct INPUT { public uint type; public INPUT_UNION u; }

        [DllImport("user32.dll", SetLastError = true)]
        static extern uint SendInput(uint nInputs, INPUT[] pInputs, int cbSize);

        [DllImport("user32.dll")]
        static extern bool GetCursorPos(out POINT lp);

        [DllImport("user32.dll")]
        static extern bool SetCursorPos(int X, int Y);

        // mouse_event bypasses UIPI at kernel driver level — works from non-elevated processes
        [DllImport("user32.dll")]
        static extern void mouse_event(uint dwFlags, int dx, int dy, uint dwData, UIntPtr dwExtraInfo);

        [DllImport("user32.dll")]
        static extern void keybd_event(byte bVk, byte bScan, uint dwFlags, UIntPtr dwExtraInfo);

        const uint INPUT_MOUSE    = 0;
        const uint INPUT_KEYBOARD = 1;

        const uint MOUSEEVENTF_MOVE        = 0x0001;
        const uint MOUSEEVENTF_LEFTDOWN    = 0x0002;
        const uint MOUSEEVENTF_LEFTUP      = 0x0004;
        const uint MOUSEEVENTF_RIGHTDOWN   = 0x0008;
        const uint MOUSEEVENTF_RIGHTUP     = 0x0010;
        const uint MOUSEEVENTF_MIDDLEDOWN  = 0x0020;
        const uint MOUSEEVENTF_MIDDLEUP    = 0x0040;
        const uint MOUSEEVENTF_ABSOLUTE    = 0x8000;
        const uint MOUSEEVENTF_WHEEL       = 0x0800;
        const uint MOUSEEVENTF_HWHEEL      = 0x1000;

        const uint KEYEVENTF_EXTENDEDKEY = 0x0001;
        const uint KEYEVENTF_KEYUP       = 0x0002;
        const uint KEYEVENTF_UNICODE     = 0x0004;

        static readonly int INPUT_SIZE = Marshal.SizeOf(typeof(INPUT));

        static void Main(string[] args)
        {
            Console.OutputEncoding = Encoding.UTF8;
            Console.WriteLine("READY");
            Console.Out.Flush();

            using (var reader = new StreamReader(Console.OpenStandardInput(), Encoding.UTF8))
            {
                string line;
                while ((line = reader.ReadLine()) != null)
                {
                    if (string.IsNullOrWhiteSpace(line)) continue;
                    string[] parts = line.Split(' ');
                    string cmd = parts[0];

                    try
                    {
                        switch (cmd)
                        {
                            case "MOVE":
                                MoveMouse(int.Parse(parts[1]), int.Parse(parts[2]));
                                break;

                            case "CLICK":
                                string btn = parts.Length > 1 ? parts[1] : "left";
                                MouseButton(btn, true);
                                MouseButton(btn, false);
                                break;

                            case "DBLCLICK":
                                MouseButton("left", true);
                                MouseButton("left", false);
                                Thread.Sleep(30);
                                MouseButton("left", true);
                                MouseButton("left", false);
                                break;

                            case "DOWN":
                                MouseButton(parts.Length > 1 ? parts[1] : "left", true);
                                break;

                            case "UP":
                                MouseButton(parts.Length > 1 ? parts[1] : "left", false);
                                break;

                            case "SCROLL":
                                int sdx = int.Parse(parts[1]);
                                int sdy = int.Parse(parts[2]);
                                if (sdy != 0) MouseScroll(false, -sdy * 120);
                                if (sdx != 0) MouseScroll(true,   sdx * 120);
                                break;

                            case "KEYTAP":
                                byte vkTap = byte.Parse(parts[1]);
                                KeyEvent(vkTap, false);
                                Thread.Sleep((vkTap >= 0xAD && vkTap <= 0xB3) ? 30 : 5);
                                KeyEvent(vkTap, true);
                                break;

                            case "KEYDOWN":
                                KeyEvent(byte.Parse(parts[1]), false);
                                break;

                            case "KEYUP":
                                KeyEvent(byte.Parse(parts[1]), true);
                                break;

                            case "TYPE":
                                if (parts.Length > 1)
                                {
                                    string text = Encoding.UTF8.GetString(Convert.FromBase64String(parts[1]));
                                    TypeUnicode(text);
                                }
                                break;
                        }
                    }
                    catch { }
                }
            }
        }

        // ─── Mouse ──────────────────────────────────────────────────────────

        static void MoveMouse(int dx, int dy)
        {
            // mouse_event bypasses UIPI — works from non-elevated Node.js child process
            mouse_event(MOUSEEVENTF_MOVE, dx, dy, 0, UIntPtr.Zero);
        }

        static void MouseButton(string btn, bool down)
        {
            uint flags;
            if      (btn == "right")  flags = down ? MOUSEEVENTF_RIGHTDOWN  : MOUSEEVENTF_RIGHTUP;
            else if (btn == "middle") flags = down ? MOUSEEVENTF_MIDDLEDOWN : MOUSEEVENTF_MIDDLEUP;
            else                      flags = down ? MOUSEEVENTF_LEFTDOWN   : MOUSEEVENTF_LEFTUP;

            var inp = new INPUT[1];
            inp[0].type = INPUT_MOUSE;
            inp[0].u.mi.dwFlags = flags;
            inp[0].u.mi.dwExtraInfo = UIntPtr.Zero;
            SendInput(1, inp, INPUT_SIZE);
        }

        static void MouseScroll(bool horizontal, int amount)
        {
            var inp = new INPUT[1];
            inp[0].type = INPUT_MOUSE;
            inp[0].u.mi.dwFlags    = horizontal ? MOUSEEVENTF_HWHEEL : MOUSEEVENTF_WHEEL;
            inp[0].u.mi.mouseData  = (uint)amount;
            inp[0].u.mi.dwExtraInfo = UIntPtr.Zero;
            SendInput(1, inp, INPUT_SIZE);
        }

        // ─── Keyboard ───────────────────────────────────────────────────────

        static bool IsExtendedKey(byte vk)
        {
            return (vk >= 0x21 && vk <= 0x28) || // Page/Arrow/Home/End/Insert/Delete
                   vk == 0x2D || vk == 0x2E ||   // Insert, Delete
                   vk == 0x5B || vk == 0x5C ||   // Win keys
                   vk == 0x11 || vk == 0x12 ||   // Ctrl, Alt (right-side)
                   (vk >= 0xAD && vk <= 0xB3);   // Volume & Media keys
        }

        static void KeyEvent(byte vk, bool keyUp)
        {
            if (vk >= 0xAD && vk <= 0xB3)
            {
                keybd_event(vk, 0, (uint)(keyUp ? 2 : 0), UIntPtr.Zero);
                return;
            }
            var inp = new INPUT[1];
            inp[0].type = INPUT_KEYBOARD;
            inp[0].u.ki.wVk   = vk;
            inp[0].u.ki.wScan = 0;
            inp[0].u.ki.dwFlags = (keyUp ? KEYEVENTF_KEYUP : 0) |
                                  (IsExtendedKey(vk) ? KEYEVENTF_EXTENDEDKEY : 0);
            inp[0].u.ki.time = 0;
            inp[0].u.ki.dwExtraInfo = UIntPtr.Zero;
            SendInput(1, inp, INPUT_SIZE);
        }

        static void TypeUnicode(string text)
        {
            if (string.IsNullOrEmpty(text)) return;
            var inputs = new INPUT[text.Length * 2];
            int idx = 0;
            foreach (char c in text)
            {
                inputs[idx].type = INPUT_KEYBOARD;
                inputs[idx].u.ki.wVk   = 0;
                inputs[idx].u.ki.wScan = (ushort)c;
                inputs[idx].u.ki.dwFlags = KEYEVENTF_UNICODE;
                inputs[idx].u.ki.dwExtraInfo = UIntPtr.Zero;
                idx++;

                inputs[idx].type = INPUT_KEYBOARD;
                inputs[idx].u.ki.wVk   = 0;
                inputs[idx].u.ki.wScan = (ushort)c;
                inputs[idx].u.ki.dwFlags = KEYEVENTF_UNICODE | KEYEVENTF_KEYUP;
                inputs[idx].u.ki.dwExtraInfo = UIntPtr.Zero;
                idx++;
            }
            SendInput((uint)inputs.Length, inputs, INPUT_SIZE);
        }
    }
}
