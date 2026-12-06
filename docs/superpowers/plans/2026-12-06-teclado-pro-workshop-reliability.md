# Teclado Pro — Modo Oficina Reliability Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Make Modo Oficina profile/backup restoration deterministic and prevent users from silently losing pending keyboard-layout edits.

**Architecture:** Keep deterministic rules in the pure Kotlin policy/editor helpers and make the Android service delegate to those rules. Restore must distinguish user-managed profile/layout collections from ordinary preferences, then reload the service's cached state before rendering. Layout UI must reuse the tested row-move operation and retain an uncommitted editing session when reopened.

**Tech Stack:** Kotlin, Android SharedPreferences, Android InputMethodService, JUnit 4, GitHub Actions.

**Spec:** `docs/MODO_OFICINA_AUDITORIA_E_PLANO.md`

## Global Constraints

- Work only on `main`; do not create branches or merge.
- Preserve the 100 TTF files and the existing keyboard service/settings.
- Do not add vector libraries or vector ZIP resources.
- Do not change typing behavior or add controls above the letter keys.
- Do not delete files, branches, or publish releases.
- Verify unit tests and Release APK build through GitHub Actions.

## Review Focus

- Applying a profile removes stale ordinary preferences without deleting profile definitions or named layouts.
- Full backup restoration can replace managed profile/layout collections while retaining sensitive credentials.
- Profile snapshots do not recursively contain the profile registry or named layout archive.
- Moving a selected key to another row uses the same validated operation as drag-and-drop and marks the edit pending.
- Reopening the editor preserves pending rows and pending changes; explicit discard remains deliberate.

---

### Task 1: Deterministic preference restoration

**Files:**
- Modify: `WorkshopConfigPolicy.kt`
- Modify: `SuperKeyboardService.kt`
- Modify: `WorkshopBackupActivity.kt`
- Test: `tests/WorkshopConfigPolicyTest.kt`

**Interfaces:**
- Produces `WorkshopConfigPolicy.isProfileManagedKey(key: String): Boolean`.
- Produces `WorkshopConfigPolicy.keysToRemove(existingKeys: Set<String>, importedKeys: Set<String>, preserveProfileData: Boolean): Set<String>`.

- [x] Add tests proving stale preferences are removed, profile/layout stores are retained for profile application, full restore can replace those stores, and sensitive keys are never removed.
- [x] Run the policy tests and confirm the missing API fails compilation.
- [x] Implement the tested policy and use it in both service-level profile/clipboard restore and file backup restore.
- [x] Save profile snapshots without profile registry/named-layout archive data.
- [x] Reload keyboard, palette, toolbar, and suggestion state after applying a profile.
- [x] Run the full unit-test suite and Release build.

### Task 2: Safe layout-editor session handling

**Files:**
- Modify: `WorkshopLayoutEditor.kt`
- Modify: `SuperKeyboardService.kt`
- Test: `tests/WorkshopLayoutEditorTest.kt`

**Interfaces:**
- Reuse `WorkshopLayoutEditor.move(...)` for the selected-key row-move action.
- Add a pure `shouldResumeSession(hasPendingChanges: Boolean): Boolean` decision used by the editor entry point.

- [x] Add tests for appending a selected key to another row and resuming only a pending session.
- [x] Run the editor tests and confirm the new session decision fails before implementation.
- [x] Implement session preservation, pending-state updates, and explicit confirmation before discarding edits.
- [x] Run the full unit-test suite and Release build.

### Task 3: Non-destructive restore preview

**Files:**
- Create: `KeyboardLayoutRowsCatalog.kt`
- Modify: `SuperKeyboardService.kt`
- Test: `tests/KeyboardLayoutRowsCatalogTest.kt`

**Interfaces:**
- Produces `KeyboardLayoutRowsCatalog.defaults(layer, keyboardLayout, keyboardLanguage, showAccentKey, showLanguageKey, numberRowEnabled, shiftState)`.

- [x] Add tests for all five layers, alternate layouts, Spanish extra key, number-row visibility, and shift state.
- [x] Run the new tests and confirm the missing catalog fails before implementation.
- [x] Use one shared default-row source in both keyboard rendering and the editor's restore preview.
- [x] Keep reset operations in memory until the user confirms Apply; cancel must leave persisted rows and sizes unchanged.
- [x] Run the full unit-test suite and Release build.

### Task 4: Scope key dimensions to each keyboard layer

**Files:**
- Modify: `WorkshopLayoutEditor.kt`
- Modify: `SuperKeyboardService.kt`
- Test: `tests/WorkshopLayoutEditorTest.kt`

**Interfaces:**
- Produces `WorkshopKeySizePolicy.key(layer, key)` and `WorkshopKeySizePolicy.resolve(layer, key, values, default)`.

- [x] Add tests proving a size override on one of the five layers does not change the same key on another layer.
- [x] Preserve legacy global size values as fallback for existing installations.
- [x] Store new width/height overrides with a layer-qualified key.
- [x] Make restoring one layer override its defaults without deleting sizes on other layers.
- [x] Run the full unit-test suite and Release build.

### Task 5: Wire dimension controls to real visible components

**Files:**
- Modify: `WorkshopModels.kt`
- Modify: `SuperKeyboardService.kt`
- Test: `tests/WorkshopDimensionPolicyTest.kt`

- [x] Add a catalog test proving every size target maps to a visible, editable component.
- [x] Replace the obsolete hidden-tab target with the live ribbon category selector/rail while preserving the stored `tabs` preference key.
- [x] Make the size preview use the same row catalog as the live keyboard and show the category selector being resized.
- [x] Remove stale sizing code for the detached legacy tabs row.
- [x] Run the full unit-test suite and Release build.

### Task 6: Final audit

- [x] Compare changed files with this plan and the existing Modo Oficina acceptance criteria.
- [x] Confirm the 100-font build guard remains unchanged.
- [x] Inspect GitHub Actions test/build logs and the generated Release artifact.
- [x] Report device-only validation limits honestly; do not claim manual Android interaction was tested without a device.


## Verificação final

- [x] Testes unitários executados pelo GitHub Actions: 42 testes aprovados.
- [x] Build Release concluído no run 455.
- [x] Verificação de 100 arquivos TTF aprovada.
- [x] Branch `main` preservada; nenhuma branch foi excluída e nenhum merge/release foi feito.
- [x] Limitações de validação em dispositivo registradas.

**Limitação externa:** não houve teste manual em um aparelho Android físico nesta sessão. A validação final de digitação, IME e gestos no dispositivo continua pendente.
