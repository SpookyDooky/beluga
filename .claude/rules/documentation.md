# Documentation rules

## 1. Don't quote exact error messages
Say what causes the error and what happens, and leave the message itself out. The
error should explain itself when it shows up, and a quoted message goes out of
date when the code changes.
- Do: "Configuring more than one block fails startup with a descriptive error."
- Don't: "... fails startup with a message such as `Exactly one of [...] must be configured`."
