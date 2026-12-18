# STC Forestry — Windows PC Guide (Sinhala & English)

## 1. Android App එකේ දැනට ඇති සියලුම Data එකක්වත් නැති නොවී Windows PC එකට ගැනීම (100% Data Transfer)
1. Android App එකේ ඉහළ තීරුවේ ඇති **Saved (Folder icon)** බොත්තම ඔබන්න.
2. **"Export All Data for Windows PC"** බොත්තම ඔබා `STC_Forestry_Windows_Backup_YYYY-MM-DD.json` ගොනුව Phone එකට Save කරගන්න. (මෙහි ඔබ දැනට ඇතුළත් කර ඇති Survey එක සහ Save කර ඇති සියලුම Plantations, Plots, Map boundaries, Roads, Coupes, Depots සහ Signatures 100% අඩංගු වේ.)
3. එම `.json` ගොනුව Windows PC එකට Copy කරගන්න (USB, WhatsApp, Bluetooth, හෝ Google Drive මගින්).
4. Windows PC App එක විවෘත කර ඉහළ තීරුවේ **Load** (හෝ **Saved -> Import Backup / Survey**) ඔබා එම `.json` ගොනුව තෝරන්න. සියලුම දත්ත එලෙසම Load වේ!

---

## 2. Windows PC එකේ App එක Run කරන ආකාරය

### Option A: ක්ෂණිකව Run කිරීම (Install නොකර — නිර්දේශිතයි)
1. `windows-desktop` ෆෝල්ඩරය ඇතුළේ ඇති **`Launch_STC_Forestry_Windows.bat`** file එක Double-Click කරන්න.
2. Windows 10/11 වල ඇති Microsoft Edge / Chrome හරහා වෙනම Windows Desktop App කවුළුවක් ලෙස විවෘත වේ (Dedicated Persistent Profile `%LOCALAPPDATA%\STC-Forestry-Profile` සමඟ).
3. වඩාත් ආරක්ෂිත වීමට **Saved -> Link Windows PC File for Auto-Save** ඔබා PC එකේ Documents ෆෝල්ඩරයේ `.json` file එකක් Link කරගත් විට ඔබ වෙනස් කරන හැම දෙයක්ම එසැණින් PC Hard Drive එකට Auto-Save වේ.

### Option B: Standalone Windows `.exe` Installer / Portable App එකක් සෑදීම
Node.js ස්ථාපිත Windows PC එකක `windows-desktop` ෆෝල්ඩරය තුළ Terminal/CMD විවෘත කර:
```cmd
npm install
npm start
```
`.exe` Installer සහ Portable `.exe` සෑදීමට:
```cmd
npm run dist:win
```
(`dist-win` ෆෝල්ඩරය තුළ `.exe` ගොනු සෑදේ; සියලු දත්ත ස්වයංක්‍රීයව `%APPDATA%\STC Forestry\stc_workspace.json` හි සුරැකේ.)

---

## 3. Windows Keyboard Shortcuts
- **Ctrl + S**: සියලු දත්ත Local & Linked PC File වෙත Save කිරීම
- **Ctrl + Shift + S**: සම්පූර්ණ Full Backup (`.json`) File එකක් Download කිරීම
- **Ctrl + O**: Android හෝ PC Backup (`.json`) File එකක් Load කිරීම
- **Ctrl + P**: A4 Report Print කිරීම / PDF ලෙස Save කිරීම
- **F11**: Plantation Mapping Editor හිදී Full-Screen Map Mode මාරු කිරීම
