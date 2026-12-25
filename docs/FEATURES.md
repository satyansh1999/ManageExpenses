# Features

What Kakei 16.0.0 does. What it does not do is in [LIMITATIONS.md](LIMITATIONS.md).

## Finding your way

- Four tabs: **Groups**, **Insights**, **Compare** and **Search**. Each remembers where you were. Tapping Search again starts typing. On a wide screen they are at the side, and they hide while the keyboard is open.
- The gear at the top opens the settings. While the app lock is on, there is a padlock next to it that locks at once.
- What you have typed stays when you turn the phone, or when Android closes the app in the background. If you go back from a sheet in which you have changed something, the app asks before it discards the changes. "Cancel" does not ask.
- What changes on the screen moves: totals roll, bars and rows go to their new places, and a group opens out of its card. If animations are turned off in the phone, everything is there at once.
- From Android 14 on, the back gesture shows where it leads before you let go.

## Groups

Every expense belongs to a group. The folder with the plus, at the top of the first screen, adds one. There are two kinds:

- A **month**, such as "Mar 2026". You choose the month and the year; the app suggests the current month, or the next one that has no group yet.
- A **custom** group, such as a trip or a household, with a name and, if you like, a first and a last day.

The first screen shows every group with its own total. Months are sorted by year, the newest first; custom groups have a section of their own. Tapping the title of a year or of the custom groups closes or opens it. At first the latest year and the custom groups are open. A closed one shows how many groups it has. As long as there is nothing, the first screen offers to add a group or to import a backup.

**Total.** Above the groups is the total of this month. Tapping its label changes it to last month, this year, since a date of your choice or all time, or hides it. The settings have the same choice, under "Appearance", and bring it back. Tapping the amount shows its expenses. It counts expenses by their own date, whatever group they are in, so it can differ from the total of a month group; for a month, the line below says how much of it is in other groups.

**Menu.** Pressing a group for a moment opens a menu: edit it, compare it with others, or delete it. The ⋮ button on the screen of a group opens the same menu.

Editing a group can change its name, its dates or its kind. Its expenses stay as they are. A group name is unique; the app says so if a name is taken. Upper and lower case count as different, so "Food" and "food" are two groups.

## Expenses

- Opening a group shows its total and its expenses. The sort button offers newest, oldest or largest first.
- In a month, two arrows lead to the month before and after it that has a group.
- "+" adds an expense, in a group to that group. On the first screen the expense goes to the group of the month of its date, which is created if needed, unless you choose another; a message says where it went. If the date lies in a custom group with a first and a last day, such as a trip, a button offers that group. "+" makes way while you scroll down, except with a screen reader. The new expense is lit for a moment in the list, and "+" is a tick for a second.
- The sheet starts with the amount. "Next" on the keyboard goes to the title.
- Below them is a row of the categories you use most: up to 6, from your last 100 expenses that have one. "All…" shows every category. A second tap on the chosen one takes it off again.
- Tapping an expense opens it for editing. Small buttons show the type, the date and the group; tapping one changes it. "Split" and "Tags" are there as well; see [Splitting an expense](#splitting-an-expense) and [Tags](#tags). The two icons at the bottom add a note or a photo.
- Tapping the amount of an expense that is already there selects it: a digit replaces it, an operator such as `+` continues it.
- Swiping an expense to the left deletes it, in a group, in the search and behind a chart. So do the Delete key of a keyboard, an action of a screen reader and the bin in the editor. The app does not ask; "Undo" brings the expense back, or all of them if you delete several quickly one after the other. Only if you have changed something in the editor does the bin ask first, because Undo cannot bring that back.
- An expense needs a title of at most 200 characters and an amount other than zero, up to 999,999,999.99 on either side of it. A negative amount, such as `-50` for a refund, lowers the totals. Amounts are stored as whole hundredths, so totals have no rounding errors.
- A new expense gets the current date and time. In the group of another month it gets the last day of a past month or the first day of a future one. A calendar changes the date; the time stays and decides the order within a day.
- Dates are kept as local time without a time zone: travelling does not move an expense to another day.

**Where the money went.** Below the total, a bar shows the shares of the categories and names the three largest. Tapping it opens the whole list, by category and by type, with percentages and amounts. Tapping a line there filters the group by it. The bar follows the filters.

**Filters.** The chips above the expenses filter them by date, category, type, amount and, if there are several, currency, and by tag as soon as there is one. The total and the number then are those of the expenses that are shown. They work as in the [search](#search).

**Suggestions.** While you type a title, the app offers earlier titles that contain it, the latest first, each with its last amount. Choosing one fills in the title, the category and the type, and the amount with its currency. What you have already typed or chosen yourself stays.

**Sums.** The amount field works as a calculator: type `120+35` or `(80+40)/3`. A row above the keyboard has the keys for `+`, `-`, `×`, `÷` and brackets. The result is shown while you type and is saved rounded to two decimals.

**Duplicate and move.** Duplicating opens a copy, dated like a new expense, to check before you save it. Moving puts the expense into another group. Both keep the tags.

**Note and photos.** An expense can have a note of up to 2,000 characters, and up to 5 photos, for example of the receipt.

- Photos are taken with the camera app or chosen from those on the phone. The app keeps a copy of its own, at most 2,048 pixels on the longer side and without the place where the picture was taken. The original of a chosen photo stays where it is.
- The editor shows them small. Tapping one opens it over the whole screen, where you can zoom in.
- A small icon in the list marks expenses that have a note or photos.
- Photos stay with their expense in the trash and are deleted together with it.

## Adding several expenses

The button with the list and the plus, at the top of a group, is called "Add several". It opens a screen with one expense below the other, for example for the receipts of a day. One of them is open; a tap on another opens that one.

- Each has a title and an amount, also as a sum, and if you like a currency, a date, a category, a type, tags, a note and up to 5 photos. A new one starts with the date, the currency and the rate of the one before it.
- "Next" on the keyboard goes from the amount to the title, and from there to the next expense. "Add row" adds one as well. There can be up to 30.
- An expense can be removed; a message offers to bring it back for 8 seconds. Empty ones are not saved.
- The button at the bottom says how many will be saved. All are saved together. If something is missing in one of them, the app shows where, and saves nothing.
- "Undo" afterwards moves all of them to the trash.
- Nothing is lost when you turn the phone, while the app is locked, or when Android closes the app in the background. If the group has been deleted meanwhile, you can choose another one.

**One receipt for all.** The button with the receipt, at the top of the screen, takes or chooses one photo for all of them. A line says which expenses have it, and each one can do without it. Every expense gets a copy of its own when you save, so deleting one later does not touch the others.

## Splitting an expense

A supermarket bill can be groceries, a present and something for the house. "Split", one of the small buttons in the editor of an expense, divides it into parts, on the same kind of screen as for several expenses.

- At the top are the total of the bill and what is left to assign. A new part starts with what is left, and "Take the rest" gives it to the part that is open. You can save when nothing is left, to the hundredth.
- Each part has a title, a category, a type, tags, a date, a note and photos of its own. A new part starts with the tags of the first one. All have the currency and the rate of the expense.
- The first part is the expense itself: it keeps its photos and note, and its place in a recurring expense. The others are new expenses in the same group.
- If you have changed something in the editor, the app offers to save that first.
- A new expense can be split before it is saved. If there is no amount yet, the app asks for the total. On the first screen, "Split" is there only if the group of the month exists already.
- A part can be split again. It then belongs to the same split as before.
- "Use a photo of this expense" makes one of its photos the receipt of all parts.

Afterwards the parts are expenses like any others: they can be edited, moved and deleted one by one, and the totals do not change. A small icon marks them in every list, as long as at least one other part is not in the trash. When you open one, a line says how many parts there are and what they come to. A tap on it shows all of them, in whatever group they are, and a tap there opens a part without closing the first one. A duplicate of a part belongs to no split.

"Undo", right after splitting, makes one expense of the parts again, exactly as it was. Photos that the first part got during the split are then deleted for good. If the expense has been changed since, the app says so and leaves everything as it is.

## Currencies

- An expense is in rupees unless you choose another currency: tap the sign at the start of the amount field and pick one from the list, which has a search field.
- For a foreign currency there is a field for what one unit of it is worth. You type the rate; the app never goes online. It remembers the rate and suggests it the next time. Below the field you see what the amount is worth.
- Each expense keeps the rate it was entered with. Changing the rate later, in another expense or in the settings, does not change it.
- Lists show the amount as you entered it, and below it what it is worth. The total of a group says how many of its expenses are converted.
- "Main currency", in the settings under "Money", is the currency of all totals, comparisons and the widget. If you change it, the app asks what the new one is worth and works out every total again. The amounts of the expenses stay as they are, so you can change back.
- "Exchange rates" lists what every currency is worth and lets you change it for expenses that are still to come.

## Recurring expenses

Rent, subscriptions and whatever else comes again. The settings have a list of them, under "Organise". It says how often each one comes and when next, or that it is paused or has ended. Above the list is what those that go on cost together in an average month, in the main currency. Those without an exchange rate are left out, and the app says so.

- A recurring expense has a title, an amount in any currency and, if you like, a category, a type, tags and a note. Each expense that it adds gets the tags that it has at that time. It comes every day, week, month or year, or every so many of them, from a first day on and, if you like, until a last one.
- The expense goes to the group of its month, which is created if it does not exist, or always to the same custom group.
- The app adds it when its day has come. If the phone was off, or you have not opened the app for a while, it adds what is missing. Each one is added only once, also after restoring a backup or if you delete one of them.
- One that comes on the 31st comes on the last day of shorter months.
- If the first day has passed, the app asks before it adds the expenses since then.
- You can change, pause and delete a recurring expense. This affects only the expenses still to come. What would have come during a pause is not added later.
- A small icon marks the expenses that belong to a recurring one.

**Repeat.** The button with the two arrows, at the top of an expense that you have opened, makes a recurring expense from it. The expense is the first one. The new one starts with its saved title, amount, category, type, tags and note, not with changes that you have not saved yet, and without its photos. If the expense already belongs to a recurring one, the button opens that.

## Adding from the home screen

- The **widget** is a round button with a "+" that adds an expense. It takes one cell and can be made larger; it stays round. Its colours are those of the theme Navy, light or dark like the home screen, whatever is chosen in the app.
- Holding the app icon offers **New expense**.

Both open the sheet for a new expense over the home screen. It has all that the one in the app has, also tags, a note and photos; only splitting has to be done in the app. The expense goes to the group of the month of its date, which is created when you save if it does not exist; you can choose another group, and a trip of these days is offered as on the first screen.

While the [app lock](#app-lock) is on, adding still needs no PIN, but the sheet then shows nothing that you have entered before:

- There are no suggestions and no row of usual categories, and no trip is offered.
- Tags have to be typed. One that exists already is used, but the sheet does not tell you so.
- Only the categories and types that the app starts with are offered, and of these only the ones you have not renamed.
- The expense always goes to the group of its month. You can move it later in the app.

## Categories and types

An expense can have a **category**, which says what the money was spent on, and a **type**, which says how necessary it was. Both can be "Not set".

- The app starts with the categories Food, Groceries, Travel, Rent, Bills, Shopping, Health, Entertainment, Education, Investment, Gifts and Other, and the types Need, Want and Savings/Investment.
- A category can have a usual type. Choosing the category fills it in, unless you have already chosen a type yourself.
- In the settings, under "Organise", you can add, rename, recolour and delete both, and choose the icon and the usual type of a category. There are 45 icons and 12 colours. Two categories cannot have the same name, and here "Food" and "food" are the same.
- **Order.** Drag a row by its handle to move it, for example what you use most to the top. A screen reader has "Move up" and "Move down" for it. All lists to choose from have this order. A new category or type goes to the end.
- Before a category or type is deleted, the app says how many expenses use it, and how many of them are in the trash. These become "Not set".

## Tags

Tags are your own words for expenses, across categories and groups: "Goa 2026", "Work", "To claim back". An expense can have up to 10.

- "Tags", the last of the small buttons in the editor of an expense, opens a field. A comma, a semicolon or Enter ends a tag, and so does Save. Pasting "Goa, Work" makes two. A tap on a tag takes it off again.
- Below the field are suggestions: first the tags of the latest expense with the same title, then those used last. While you type, the app offers all tags that contain the text, and says whether it would be a new one.
- A tag has up to 30 characters. A `#` at its start is left out, and capital letters make no difference: "GOA" becomes the "Goa" that is there.
- A list of expenses shows the tags in a line of their own, as many as fit, and then how many more there are.
- "Tags" in the settings, under "Organise", lists all of them in alphabetical order, each with the number of its expenses. One that neither an expense nor a recurring expense has any more disappears by itself. It comes back with "Undo", or when an expense that has it leaves the trash.
- Tapping a tag there renames it, everywhere at once. If you give it the name of another tag, the app offers to merge the two.
- Before a tag is merged or deleted, the app says how many expenses have it, and how many of them are in the trash; before it is deleted, also how many recurring expenses and saved searches use it. No expense is deleted. Neither can be undone.

## Several expenses at once

Press an expense for a moment to select it, in a group or in search results, then tap others or choose "Select all". For all selected expenses you can:

- set the category, the type or both,
- add and remove tags,
- move them to another group,
- delete them.

"Tags" is behind ⋮. It lists the tags of the selected expenses and says how many of them have each one. A tap adds a tag to all of them or takes it off; what you do not touch stays as it is on every expense. An expense that would get more than 10 tags is left as it was, and the message says how many these are.

A group that has expenses without a category says how many there are. Tapping that selects exactly these.

## Insights

Shows how all spending changes over time, whatever group it is in. An expense counts in the month and on the day of its own date, so a trip can be in several months, and the numbers can differ from the total of a month group.

The tab consists of sections. Five are shown at first, and nine more are waiting until you want them; [Customise](#customise) shows, hides and orders them. A section for which there is too little to show says what it needs.

The chips at the top choose the time: 3 months, 6 months, 12 months, this year, or dates of your choice. They are for all sections except those that name a time of their own, and are only there if one of the others is shown.

The five that are there at first:

- **Spending by month**: a bar for each month. The current one is pale, because it is not over. The dashed line is the average of the full months. It leaves out the current month and those before your first expense; a month in between without expenses counts as zero.
- **Categories by month**: starts with the category with the largest total. Choose up to five, also "Not set". **Separate** draws a line for each, **Combined** adds them up to one bar per month.
- **Types by month**: **Amounts** divides each bar into needs, wants and so on. **Share** makes all bars the same height and shows percentages.
- **Calendar**: one month. Swipe to the side, or use the arrows, for the others. A tap on a day opens its expenses. The more was spent on a day, the darker it is. The five shades go by the order of the days, not by the amount, so that a day with the rent does not make all others look the same.
- **Days of the week**: what is spent on an average Monday, Tuesday and so on, also counting the days without expenses. It has a time of its own, from the last 4 weeks to all time, and can leave out recurring expenses.

The nine that you can add:

- **Month-end estimate**: what this month will probably cost. It adds up what is spent, what you have entered for later days, what recurring expenses will still add, and the days that are left at your pace. Your pace is what an average day of this month has cost so far, without recurring expenses and without the most expensive day, so that one large purchase does not count for every day to come. The estimate starts on the fifth day.
- **Year against year**: each month beside the same month a year before, and the difference. It has at most the latest 12 months of the chosen time. Both years always have the same days, so the current month counts only until today in both. A tap on a month asks which of the two you want to see.
- **Category shares**: how much of the money each category took, the largest first. A long list shows 8 until you tap "Show all". If more came back than was spent in a category, it lowers the total and has no share.
- **What changed**: the categories that went up or down most in the last full month, against the average of up to 6 months before it. At most three went up and three went down.
- **Biggest expenses**: the 5, 10, 20 or 50 largest, at first 10; "Top 10" changes it. Tapping one opens it for editing.
- **Categories by weekday**: what you spend in each category on an average Monday, Tuesday and so on. The more, the darker the square; each category has its own scale. Tap a square to choose it, or move your finger to the side, to read its amount. Tap a name to see the expenses. It has a time of its own, at first the last 3 months. With more than 8 categories, the last row adds up all others.
- **No-spend days**: on how many days you spent nothing, and the longest run of them. Today does not count, because it is not over. A day on which you only got money back is a no-spend day; a day with an expense and an equal refund is not.
- **Fixed or flexible**: how much of each month you had to spend, and how much was up to you. See [Flexible spending](#flexible-spending).
- **Currencies**: how much you spent in each currency, and what it was worth, each expense at its own rate.

Biggest expenses, Categories by weekday and No-spend days leave out recurring expenses at first, or the rent would be in every list. Each has a switch to count them.

### Flexible spending

Flexible is what you could have kept, such as a dinner out; the rent is not. The first of these that applies decides:

1. **You**: "Flexible spending" in the editor of an expense, also in quick add. Until you touch the switch, it shows what the app has decided, and the line below it says why. Setting it back to that leaves the choice to the app again.
2. **Recurring expenses** are not flexible, neither those that one has added nor the one that it was made from.
3. **Wants** are flexible, whatever their category is.
4. **The category** says it, with a switch in its editor in the settings. Rent, Bills and Health start as not flexible, all others as flexible.

An expense without a category that nothing else decides is flexible. If you change the switch of a category, its earlier expenses follow, except those where you have chosen it yourself. The parts of a split start with what you have chosen for the expense.

Reading a chart:

- **Move your finger** across it to read each month or day. The large amount follows, and goes back when you let go. In the calendar, hold for a moment first.
- **Tap** a month or a bar to choose it. Its numbers stay, and "See expenses" appears below the chart. A second tap on it takes the choice back. The chosen month stays while you change the time, if it is still there.
- **Tap a name** below a chart by month to follow that category or type alone; the others grow pale. A second tap brings them back.
- **"See expenses"** opens what is chosen, in the same tab; Back returns to the same place. A line with an amount in one of the lists opens its expenses at once, and so does a day of the calendar.

 A few numbers cannot be opened; [LIMITATIONS.md](LIMITATIONS.md#insights) says which. The app remembers what you have chosen, except for the month of the calendar.

### Customise

The icon with the sliders at the top of the tab opens it, and so does the last row of the tab, which says how many sections are hidden.

- Drag a section by its handle to move it, or press it for a moment first and then drag. Without dragging: tap it, then tap "Move up" or "Move down" as often as you like.
- The minus hides a section. A tap on a hidden one shows it again, as the last one. What you have chosen inside a section stays.
- You can hide all of them. The tab then only has a button that leads back here.
- "Reset" shows the first five in their original order and hides the others. It asks first.
- Every change counts at once. A hidden section is not calculated, so it costs no time.

## Compare

Compares 2 to 12 groups of either kind. It starts with the latest three months and remembers your choice. "Latest 3 months", "Latest 6 months" and "This month and a year ago" move on with the calendar; groups that you pick yourself stay. With more than 10 groups, the list to pick from has a search field, here and wherever a group is chosen.

- **Totals**: one bar for each group.
- **Categories**: each category in all groups, side by side. Tapping a bar chooses it, and "See expenses" shows its expenses in the same tab; Back returns to the chart.
- **Types**: how much of each group was a need, a want or savings, with percentages.
- **By day**, if all groups are months: how the spending grew from day to day. Move your finger across it to read a day, or tap one to choose it. The chips above it filter it by category, type and tag. They are only for this view, and are forgotten when you close the app.

All amounts can also be read as text, and a screen reader gets a description of the charts.

## Search

Finds expenses in all groups by their title, their note and their tags. Capital letters and accents make no difference. If only a tag contains the text, the row shows that one first and marks it. Before you search, it shows the 20 latest expenses. The bookmarks at the top open your [saved searches](#saved-searches). Below the search field is a row of chips, which scrolls to the side. Each opens its choices:

- **Date**: this month, last month, this year, from a date, or between two dates. The first three move on with the calendar, also while a list is open: "This month" is always the current one,
- **Category** and **Type**: one or several, also "Not set",
- **Tag**, as soon as there is one: one or several, also "No tag". With two or more you choose whether an expense needs any of them or all of them,
- **Amount**: lowest and highest, in the main currency. If you change the main currency, the limits are converted,
- **Group**: one or several,
- **Currency**, if there is more than one.

The filters work together, also without a text. An expense that has several of the chosen tags counts once. A chip that filters says by what, and its cross takes the filter away. "Clear all" takes all of them away and keeps the text. The number and the total of the results are above the list, and the sort button at the top changes their order. Tapping a result opens it for editing.

**Where the money went.** Below the total of the results is the same bar as in a group: the shares of the categories, of all results together. Tapping it opens the list by category and by type, and tapping a line there sets that filter. The bar follows the text and the filters. It is not there for the latest expenses, or if all results have the same category. The expenses behind a chart or a total have it too.

### Saved searches

"Save search", a floating button in the tab Search that is there as soon as you search, keeps the text, the filters and the order under a name. The app suggests one. What is saved is the question, not the result: opened later, it finds what matches then. "This month", "Last month" and "This year" move on with the calendar; dates that you have picked stay as they are.

- The bookmarks at the top of the tab open a sheet with all of them, each with what it looks for.
- A tap opens one, in place of what was searched before. Its name is then the title of the screen.
- If you change something afterwards, the button comes back as "Save…" and offers to update the saved search or to save a new one. Nothing is stored by itself.
- "Edit", in the sheet, opens the list of all. There, drag one by its handle to move it, or tap ⋮ to rename or delete it. Deleting asks first; no expense is deleted.
- If something that it looks for has been deleted, such as a tag, a sign marks it, and that part finds nothing. A group that comes back from the trash is found again.
- There can be up to 50. After that, one has to be deleted before another can be saved; those that are there can still be updated.

## Undo and trash

- After deleting an expense, several or a group, a message at the bottom offers "Undo" for 8 seconds. The same goes for [several new expenses](#adding-several-expenses), [a split](#splitting-an-expense) and the [tags of several expenses](#several-expenses-at-once). After a deletion it brings back exactly what was there. The cross, or a swipe to the side, closes the message earlier; what was deleted stays in the trash.
- What you delete goes to the trash, in the settings under "Data". It no longer counts in any list, total or comparison, and it is not searched or exported.
- The trash shows the day until which each entry is kept: 30 days after it was deleted. After that day the app removes it for good at one of its next starts. If you have not opened the app for more than 30 days, or the clock of the phone was wrong, the 30 days start again.
- You can restore entries one by one. If the group of an expense is in the trash too, it comes back as well, together with the expenses it had when it was deleted. If its name has been taken in the meantime, it gets a number, such as "Trip (2)". The app tells you in both cases. A part of a split that comes back belongs to its split again.
- You can also delete one entry for good or empty the trash. The app asks first.
- "Delete all" in the settings moves all groups and expenses to the trash and pauses all recurring expenses, or they would soon fill the app again. It asks first and says how many there are. "Undo" lets those that it has paused go on, as if nothing had happened. Categories, types, tags, saved searches, exported files and backups are not touched.

## App lock

Off at first. In the settings, "App lock" turns it on: the app explains the lock screen, asks for a PIN and a security question, and lets you practise.

- The lock screen is **completely black** and does not show that there is something to enter. Six zones along its edges stand for the digits 1 to 6, and the strip down the middle checks the PIN.
- The PIN has 5 to 12 digits from 1 to 6. The simplest ones, such as 11111, are refused.
- The app locks whenever you leave it, but not while you choose a file or take a photo for it, for up to 2 minutes. The padlock at the top of every tab locks at once.
- After several wrong tries you have to wait, longer each time.
- If you have forgotten the PIN, hold the strip in the middle for 2 seconds and answer the security question. Then you can set a new PIN.
- While the lock is on, the recent apps and screenshots do not show the app.
- The settings also change the PIN and the question. This and turning the lock off need the PIN.

What the lock protects and what it does not is in [SECURITY.md](SECURITY.md#1-what-is-protected-and-from-whom).

## Backup

There are two kinds of files. Both are in the settings, under "Backup". Without any groups there is nothing to export to CSV, and the settings say so. An encrypted backup can always be made, because it has more than the groups.

| | Encrypted backup (`.kakei`) | CSV file |
|---|---|---|
| Content | Everything: also photos, which expenses are parts of a split, recurring expenses, all tags, saved searches, the looks of categories, the trash and your settings, but not the app lock | Groups and expenses with their categories, types, tags, notes, currencies and rates, and which are parts of a split |
| Who can read it | Only someone with the password | Every program, and everyone who has the file |
| Good for | Keeping, and moving to a new phone | Working with the numbers in a spreadsheet |

**Encrypted backup** asks where to save the file and then twice for a password of at least 8 characters. **A lost password cannot be recovered**, and the file is useless without it. The app reads the file again after writing it, to be sure that it is complete.

**Import** adds the content of a file to what is already in the app. It takes encrypted backups, for which it asks for the password, also those that earlier versions have made (`.mebackup`), and CSV files from version 2 on. Other files are refused.

- What is already in the app stays as it is, also its tags and whether it is part of a split. Importing the same file twice adds nothing the second time.
- What is in the trash now, but was not when the file was made, comes out of it. An encrypted backup also brings back photos that you have removed from an expense since.
- An encrypted backup also brings the settings that you have never chosen on this phone: light or dark and the colour theme, the total of the first screen, your Insights, what Compare shows, and how often the automatic backup runs and how many files it keeps. What you have chosen here stays. The app lock and the automatic backup are never turned on by a backup.
- Afterwards a message says what was added, and whether settings were taken over. If something is missing, such as rows that could not be read or photos for which there was no room, it says so and stays until you close it.
- If an import fails, nothing is changed, not even a setting. If the password was wrong, you can enter it again.

### Automatic backup

Off at first. It makes backups by itself, daily, weekly or monthly, in a folder that you choose once.

- It keeps the newest 5 files, or another number up to 100. It deletes only files that it has made itself.
- The files are encrypted. You choose the password when you turn it on; the phone keeps it, encrypted. After a warning you can have CSV files instead, which have no photos, recurring expenses, saved searches, settings or trash.
- "Back up now" makes one at once. The screen shows when the last one was made.
- Android decides the exact time. If a backup is due when you open the app, it is made then.
- If a backup fails, for example because the folder is gone, a message says so each time you open the app, and the settings show it too, until a backup succeeds.

### Export to CSV

Writes all groups and expenses to one file. The suggested name contains the date and time. The trash is not exported.

### Rows to fix

If rows of a CSV file could not be read, the message leads to a list of them, with the line number, the text of the row and the reason. You can fix the date, the amount, the title and the group and add the expense, or dismiss the row. The tags in the row are shown, and the expense gets them. The list stays until you have dealt with every row; as long as there are any, the settings show how many.

The file formats and the exact rules of an import are in [DATA_FORMAT.md](DATA_FORMAT.md).

## Appearance

- "Mode" chooses light or dark, or follows the phone.
- "Colour theme" offers Navy (the default), Indigo, Nord, Solarized, Gruvbox, Catppuccin, Rosé Pine and Dracula, and on Android 12 and newer the colours of your wallpaper. Each has a light and a dark variant.
- The app icon follows the colours of the phone if themed icons are turned on (Android 13 and newer).

## About

The end of the settings has the version of the app and who developed it. It also hides a small surprise: tap the version seven times, quickly. If animations are turned off on the phone, only the note appears.

## Permissions and privacy

The app never asks for a permission, not even for photos or the camera, because it uses the camera app and the pickers of the phone. It has no internet permission, so it cannot send your data anywhere itself. A few permissions that Android grants without asking are listed in [SECURITY.md](SECURITY.md#6-automatic-backup-photos-and-permissions). Android's own backup can still copy the database to your Google account; see [LIMITATIONS.md](LIMITATIONS.md#privacy).
