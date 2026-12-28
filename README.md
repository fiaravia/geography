# A game about geography

An Android game for learning geography, with lots of different games and a daily shareable format.

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Home page with the map that fills up" width="24%"> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Question about a shape" width="24%"> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="Page of a country" width="24%"> <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" alt="Practice" width="24%">

- Five questions a day, the same for everyone as a daily challenge
- Practice mode that also allows to focus on one category
- A study mode with info on everything that could be asked, from the history of a capital to a river in a remote location.
- English and Italian are supported for now, if your language isn't there we can add it. 

It works without the internet and has no ads, no accounts and no tracking. It needs Android 10 or newer.
I also try to keep the file size as small as possible. 
Notifications can be enabled optionally and just send a daily reminder to complete the daily challenge .

## Install

Download the APK from the [latest release](https://github.com/fiaravia/geography/releases/latest). To get new versions by themselves, add `https://github.com/fiaravia/geography` to [Obtainium](https://github.com/ImranR98/Obtainium).

## Build

`.\build.ps1` builds the app on Windows. It needs Java 17 or newer, the Android platform 36 and the build tools 36.1.0. The app is written in plain Java and uses no libraries.

## Languages

The names and texts of a language are in `app/assets/texts`, and the words of the app itself in `app/res/values`. For a new language, copy the English files to folders with its code and translate them. The build lists what is still missing, and the app shows English there.

## Maps

The `.bin` files in `app/assets` hold the maps and flags. The Python scripts in `tools` make them from open data. After a change to `countries.txt` or `places.txt`, `python tools/update.py` brings them up to date.

The data comes from Natural Earth, OpenStreetMap, geoBoundaries, HydroSHEDS and others. All of them are listed with their licenses in [NOTICE.txt](app/assets/NOTICE.txt).

## License

The code is under the [GNU General Public License 3.0](LICENSE). The map files `shapes.bin`, `places.bin`, `waters.bin` and `subdivisions.bin` contain data of OpenStreetMap and are under the [Open Database License](https://opendatacommons.org/licenses/odbl/1-0/). The flags keep the license of their maker.

## About

I want to clearly disclose that the development of this app is AI-assisted. As such, I have no problem reviewing AI-generated PRs, but please review and test the code you send yourself. 

## Rules for contributions

- Keep the app small: no libraries, no Google Play services, nothing that is not needed.
- No internet, no accounts, no ads and no tracking.
- Use stock Android widgets and the theme of the system. There is one accent color, and it comes from the system.
- Keep it simple and consistent: few buttons, plenty of free space, and the same layout and text sizes on every page.
- New challenge types are always welcome, but try to stay in the theme
- No buzzwords and no meaningless numbers in the texts.
- Use only open data with a free license, and credit it in `NOTICE.txt`.
- The daily challenge has to be the same for everyone, in every language.
- Write clean code in few files, with hardly any comments, the code should explain itself.

