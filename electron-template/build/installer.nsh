; Custom NSIS hooks (electron-builder picks this up via build.nsis.include).
; Branded installer: welcome screen with sidebar art, a "start with Windows" choice,
; a proper finish screen. Also makes uninstall complete (the app lives in the tray and
; starts with the computer, so a plain uninstall used to leave files + the startup entry).

; ------------------------------------------------------------------ installer pages
!macro customWelcomePage
  !define MUI_WELCOMEPAGE_TITLE "Welcome to ${PRODUCT_NAME}"
  !define MUI_WELCOMEPAGE_TEXT "This will install ${PRODUCT_NAME} on your computer.$\r$\n$\r$\nIt only takes a moment. Click Next to continue."
  !insertmacro MUI_PAGE_WELCOME
!macroend

; shown after the folder page, before files are copied
!macro customPageAfterChangeDir
  !include nsDialogs.nsh
  !include LogicLib.nsh

  Var StartupChk
  Var StartupWanted

  Page custom StartupPageCreate StartupPageLeave

  Function StartupPageCreate
    ${if} ${Silent}
      Abort
    ${endif}
    ${if} ${isUpdated}
      Abort
    ${endif}
    !insertmacro MUI_HEADER_TEXT "Startup" "Choose how ${PRODUCT_NAME} starts"
    nsDialogs::Create 1018
    Pop $0
    ${if} $0 == error
      Abort
    ${endif}
    ${NSD_CreateLabel} 0 0 100% 36u "${PRODUCT_NAME} can open by itself when you turn on your computer, so it is ready straight away. It opens in a normal window in the middle of the screen. You can change this later in Settings."
    Pop $0
    ${NSD_CreateCheckbox} 0 46u 100% 12u "Launch ${PRODUCT_NAME} when Windows starts"
    Pop $StartupChk
    ${NSD_Check} $StartupChk
    nsDialogs::Show
  FunctionEnd

  Function StartupPageLeave
    ${NSD_GetState} $StartupChk $StartupWanted
  FunctionEnd
!macroend

; finish screen (replaces the plain default; keeps "run after finish")
!macro customFinishPage
  !ifndef HIDE_RUN_AFTER_FINISH
    Function StartApp
      ${if} ${isUpdated}
        StrCpy $1 "--updated"
      ${else}
        StrCpy $1 ""
      ${endif}
      ${StdUtils.ExecShellAsUser} $0 "$launchLink" "open" "$1"
    FunctionEnd
    !define MUI_FINISHPAGE_RUN
    !define MUI_FINISHPAGE_RUN_FUNCTION "StartApp"
    !define MUI_FINISHPAGE_RUN_TEXT "Open ${PRODUCT_NAME} now"
  !endif
  !define MUI_FINISHPAGE_TITLE "${PRODUCT_NAME} is ready"
  !define MUI_FINISHPAGE_TEXT "${PRODUCT_NAME} was installed successfully.$\r$\n$\r$\nYou will find it in the Start menu and on your desktop. Click Finish to close this window."
  !insertmacro MUI_PAGE_FINISH
!macroend

; ------------------------------------------------------------------ uninstaller pages
!macro customUnWelcomePage
  !define MUI_WELCOMEPAGE_TITLE "Remove ${PRODUCT_NAME}"
  !define MUI_WELCOMEPAGE_TEXT "This will remove ${PRODUCT_NAME} and stop it from starting with Windows.$\r$\n$\r$\nClick Next to continue."
  !insertmacro MUI_UNPAGE_WELCOME
!macroend

; ------------------------------------------------------------------ install / uninstall work
!macro customInit
  ; installing / updating: make sure no hidden background copy is still running
  nsExec::Exec 'taskkill /F /T /IM "${APP_EXECUTABLE_FILENAME}"'
  Sleep 600
!macroend

!macro customInstall
  ; apply the "Launch when Windows starts" choice (only when the page was shown:
  ; silent updates keep whatever the person chose before)
  ${if} $StartupWanted == "1"
    WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${PRODUCT_NAME}" '"$INSTDIR\${APP_EXECUTABLE_FILENAME}" --at-login'
    FileOpen $0 "$INSTDIR\startup-pref.txt" w
    FileWrite $0 "1"
    FileClose $0
  ${elseif} $StartupWanted == "0"
    DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${PRODUCT_NAME}"
    FileOpen $0 "$INSTDIR\startup-pref.txt" w
    FileWrite $0 "0"
    FileClose $0
  ${endif}
!macroend

!macro customUnInit
  ; uninstalling: stop the background (tray) copy first so every file can be deleted
  nsExec::Exec 'taskkill /F /T /IM "${APP_EXECUTABLE_FILENAME}"'
  Sleep 800
!macroend

!macro customUnInstall
  ; remove "Open when the computer starts" (Electron registers it under the product name)
  DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${PRODUCT_NAME}"
  DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${APP_FILENAME}"
  DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${APP_ID}"
  DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Explorer\StartupApproved\Run" "${PRODUCT_NAME}"
  DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Explorer\StartupApproved\Run" "${APP_FILENAME}"
  DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Explorer\StartupApproved\Run" "${APP_ID}"
!macroend
