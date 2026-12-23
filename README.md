![From the phone to an .xlsx file, and back](store/en-US/images/featureGraphic.png)

# Contacts2Xls
Import export contacts to excel

See [Google Play app page](https://play.google.com/store/apps/details?id=com.giulio.contentprovider&hl=en_US&gl=US).

<p>
  <img src="store/en-US/images/phoneScreenshots/1.png" width="24%" alt="The phone book and the Excel file, one next to the other">
  <img src="store/en-US/images/phoneScreenshots/2.png" width="24%" alt="Choosing the contacts to export">
  <img src="store/en-US/images/phoneScreenshots/3.png" width="24%" alt="What an import would change, row by row">
  <img src="store/en-US/images/phoneScreenshots/5.png" width="24%" alt="What was added, with the button to undo it">
</p>

## What it does

- **Exports** the contacts you pick to an `.xlsx` or `.xls` file, with one row for each phone number.
- **Imports** a file made by the app or by hand. First it shows, row by row, what is new, what is already on the phone
  and what needs a look; the rows can be fixed right there.
- **Only adds.** An import never changes or deletes a contact, and it can be undone.
- **Stays offline.** It has no permission to use the internet, so nothing can leave the phone unless you share the file.

It speaks English and Italian, has a dark theme, works on tablets and with TalkBack.

## Building it

You need Android Studio 2026.2 or newer, or just the SDK, with its JDK in `JAVA_HOME`. The versions are in
`gradle/libs.versions.toml`.

```powershell
.\gradlew.bat :app:testDebugUnitTest           # no phone needed
.\gradlew.bat :app:connectedDebugAndroidTest   # on an emulator: it adds some contacts, then removes them
.\gradlew.bat :app:installDebug
```

For Google Play, *Build > Generate Signed App Bundle / APK* in Android Studio: the key is not in the repository. Texts,
icon and screenshots of the listing are in [`store/`](store).

## How it is made

One module, in Kotlin with Jetpack Compose. The comments are in Italian.

- `data/` knows contacts and files, and nothing about the screen.
- `ui/` has one file for each screen, next to the pieces they share.
- In the root package, `ContactsViewModel` holds what is on the screen and decides what can be done, and `ContactsApp`
  puts everything together.

**The colours mean something.** Yellow and round is the phone, green and square is the file. Whatever is about to cross
over takes the shape and the colour of the other side, before you confirm. The reasons are in `ui/Theme.kt`.

**A person is not a row.** On Android each account has its own *raw contacts*, and a person is the union of those that
look alike. `data/PhoneBook.kt` reads people, but writes in one account only, in small batches that either go in whole or
not at all. To undo, it removes the raw contacts and the numbers it created, never the person.

**Two numbers can be the same.** `+39 333 123 4567`, `0039 3331234567` and `333 1234567` call the same phone: the rule is
in `data/PhoneNumbers.kt`, and it decides what is new and what is already there.

**No library for `.xlsx`.** It is a zip with some XML in it, and a phone book only needs cells with text: `data/Xlsx.kt`
reads and writes it. The old `.xls` goes through [JExcelApi](https://jexcelapi.sourceforge.net/).

**Files made by others.** `data/SheetLayout.kt` finds the names and the numbers from the titles of the columns, in English
or Italian, or else from what is in the cells. It also reads the files of the very first versions.

**Names that must stay.** The application id, `com.giulio.contentprovider`, and the launcher alias in the manifest are
those of the first version: with another id it would be another app, and with another alias its icon would disappear from
the home screens where people put it.

**`targetSdk` stays at 36.** From [37](https://support.google.com/googleplay/android-developer/answer/16935362), reading
the whole phone book has to be declared in Play Console: the system contact picker stops at 100 contacts, too few for an
export. From [38](https://developer.android.com/blog/posts/reliable-way-to-add-and-edit-contacts-android), an import
needs the new `MANAGE_CONTACTS` access.

## License

The code is under the [MIT license](LICENSE). The fonts, Big Shoulders and National Park, are under the SIL Open Font
License, and JExcelApi is under the GNU LGPL: the texts are in `app/src/main/res/raw/`, and the app shows them under
*Licenses*. The Gradle wrapper is under the Apache License 2.0.
