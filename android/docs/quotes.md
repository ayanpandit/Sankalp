# Reminder language and Gemini

Open **Profile → Quote language** and select English, Hindi, Hinglish or Bengali. The choice stays on this device. Switching clears the previous queue. The expanded notification leads with a quote and lists up to four tasks with elapsed and remaining time. The progress bar covers all tasks. **Open plan** and **Quiet time** open the corresponding screens.

The [server](../../web/README.md) sends Gemini a generic prompt with a changing seed. It sends no account details, tasks or notes. Each batch requests 14 lines per language. It filters duplicates, excessively long lines and links, retaining up to 120 lines per language. Configure the key and model in [Admin](../../admin/README.md).

Android reads the feed with its restricted database login. It shuffles and stores up to 24 lines, remembers the last 120 used lines and refills when five or fewer remain. Attempts are spaced at least 15 minutes apart. The receiver never waits for the network. Built-in lines in the selected language cover empty caches and outages. Test with a fresh language, expand a reminder and check the next one changes. The web client has its own language choice.
