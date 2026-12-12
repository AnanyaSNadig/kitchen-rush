# Kitchen Rush

A Java Swing app that simulates a busy restaurant kitchen. Orders come in from the counter (or from waiters on other windows over the network), three cooks work on them at the same time on their own threads, and they all share one pantry and one Grill, Fryer and Oven. Finished orders are saved to a SQLite database, and restocking the pantry needs a manager password.

Final project for **CS6103 Introduction to Java (Section I2), Fall 2026, NYU Tandon**.
Author: Ananya Shashidhara Nadig

![Order board](docs/screenshots/orders.png)

## Features

- **Orders page:** add a Burger, Fries or Pizza (buttons or keys 1, 2, 3), or start a "lunch rush" of 6 random orders. A live order board shows every order as Waiting → Cooking → Done, or Rejected.
- **Stations page:** each station shows what it is cooking with a progress bar, and each cook shows whether they are free, cooking, or waiting for a station.
- **Pantry page:** stock levels, a "can still make" count per dish, and manager-only Restock and Reset.
- **History page:** every finished or rejected order saved in SQLite, with filters, cook search, sorting, and total ingredients used. It's still there after the app is closed.
- **Manager password:** guards Restock, Reset pantry and Clear history. Stored only as a salted hash.
- **Waiter app (stretch goal):** a separate program where waiters claim a table and send orders to the kitchen over TCP. Only one waiter can hold a table at a time, and the kitchen pushes live status updates back.
- **Dark and light theme:** dark by default, switchable from the sidebar while the app runs. The choice is remembered.

| Stations | Pantry |
|---|---|
| ![Stations](docs/screenshots/stations.png) | ![Pantry](docs/screenshots/pantry.png) |

| History | Waiter app |
|---|---|
| ![History](docs/screenshots/history.png) | ![Waiter app](docs/screenshots/waiter.png) |

## Java concepts used

| Concept | Where to look | What it does |
|---|---|---|
| **Swing GUI** (FlatLaf look-and-feel) | `ui/MainFrame`, `ui/OrdersPanel`, `ui/StationsPanel`, `ui/PantryPanel`, `ui/HistoryPanel`, `ui/Theme` | Sidebar with `CardLayout` pages, `JTable` with a custom cell renderer for status pills, `JProgressBar`s, a modal password dialog. Listeners: `ActionListener`, `ItemListener`, `DocumentListener`, `ComponentListener`, `WindowListener`, key bindings. `javax.swing.Timer` and `SwingWorker` keep the window responsive. |
| **Multithreading** | `kitchen/OrderQueue`, `kitchen/Station`, `kitchen/Pantry`, `kitchen/CookWorker` | Producer/consumer queue with `synchronized`, `wait()` in a `while` loop and `notifyAll()`. Each station is used by one cook at a time. The pantry takes all of a recipe's ingredients or none, in one `synchronized` method, so two cooks can never both take the last patty. The station is released in a `finally` block. `volatile` fields and an immutable status record let the GUI read cook state safely. Cook threads only update Swing through `SwingUtilities.invokeLater`. |
| **JDBC (SQLite)** | `db/OrderHistoryDao`, `db/HistoryRecorder`, `db/ManagerStore` | Each order and the ingredients it used are saved in **one transaction** (`setAutoCommit(false)`, `commit()`, `rollback()`). Saves run on a single background writer thread (`ExecutorService`), so cooks never wait for the disk. **Every query uses `PreparedStatement` with `?` placeholders** to prevent SQL injection. The sort order can't be a placeholder, so it comes from a fixed enum (`HistorySort`). |
| **Security** | `security/ManagerAuth`, `ui/ManagerGate`, `ui/PasswordDialog` | The manager password is never stored. Only a random salt (`SecureRandom`) and a SHA-256 hash repeated 100,000 times are kept. Hashes are compared with `MessageDigest.isEqual`. Passwords are read as `char[]` and wiped after use. 3 wrong tries block login for 30 seconds, and a login lasts 2 minutes. |
| **Networking** (stretch goal) | `net/OrderServer`, `net/ClientHandler`, `net/TableRegistry`, `net/Protocol`, `waiter/*` | Multithreaded TCP server: one accept thread, one thread per waiter, and one outgoing "outbox" thread per waiter, so a slow connection can never block a cook. Tables are claimed with `ConcurrentHashMap.compute`, so when two waiters claim the same table at the same moment, exactly one gets it. All network input is checked: line length limit, name, table number and dish. |

## Requirements

- **JDK 21 or newer** (the code uses records, switch expressions and text blocks)
- **Maven 3.9+**, or Eclipse with Maven support (m2e). Maven downloads the two libraries below automatically.

## How to run

### In Eclipse

1. **File → Import → Maven → Existing Maven Projects**, and choose this folder.
2. Right-click the project → **Maven → Update Project** (downloads FlatLaf and the SQLite driver).
3. Run `kitchenrush.ui.KitchenRushApp` (**Run As → Java Application**). This is the kitchen.
4. Optional: run `kitchenrush.waiter.WaiterApp` for a waiter window. Run it again for a second waiter.

### From a terminal

Kitchen:

```bash
mvn compile exec:java
```

Waiter (in a second terminal, while the kitchen is running):

```bash
mvn exec:java -Dexec.mainClass=kitchenrush.waiter.WaiterApp
```

Console version of the threading core (no GUI, no database):

```bash
mvn exec:java -Dexec.mainClass=kitchenrush.app.ConsoleDemo
```

### Things to know on the first run

- The database file `kitchenrush.db` is created in the folder the app runs from. It isn't committed to git.
- The first time you press **Restock**, **Reset pantry** or **Clear history**, the app asks you to **create** a manager password (at least 6 characters). After that it asks for that password.
- Forgot the password? Close the app and delete `kitchenrush.db`. That also deletes the order history.
- The waiter server listens on **port 5050**, on this computer only. To let a waiter on another computer connect, start the kitchen with `-Dkitchenrush.lan=true` (terminal: `mvn compile exec:java -Dkitchenrush.lan=true`; Eclipse: Run Configurations → Arguments → VM arguments) and enter the kitchen computer's IP address in the waiter app (for example `192.168.1.20:5050`).

## How to use it (short demo)

1. On **Orders**, click **Lunch rush** a couple of times, then open **Stations**. Three cooks work at once, and a cook whose station is busy waits for it.
2. Keep ordering burgers until patties run out. The next burger is **Rejected**, and the **Pantry** shows nothing else was taken.
3. On **Pantry**, press **Restock**. Set up the manager password, then add patties.
4. Open **History**, close the app, open it again. The orders are still there.
5. Start two waiter windows, give them different names, and have both claim the same table. Only the first one gets it. Orders sent by a waiter show up on the kitchen board in the **From** column, and their status updates live in the waiter window.

## Waiter protocol

Plain text, one command per line, so you can even test it with `nc localhost 5050`.

| Waiter sends | Kitchen answers |
|---|---|
| `HELLO <name>` | `WELCOME <name>` |
| `CLAIM <table 1-12>` | `CLAIMED <table>` or `TAKEN <table> <other waiter>` |
| `RELEASE <table>` | `RELEASED <table>` |
| `ORDER <table> <BURGER\|FRIES\|PIZZA>` | `ACCEPTED <order id> <table> <dish>`, then pushed `STATUS <order id> COOKING`, `STATUS <order id> DONE` or `STATUS <order id> REJECTED <reason>` |
| `QUIT` | `BYE` |

Anything invalid gets `ERROR <message>`. A table stays claimed for 5 minutes after its last order and is freed right away when the waiter disconnects. At most 8 waiters can be connected at once.

## Project structure

```
src/main/java/kitchenrush/
  model/      Order, Dish, Ingredient, OrderStatus, StationType
  kitchen/    Kitchen, OrderQueue, Station, Pantry, CookWorker, KitchenListener   (threads)
  db/         Database, OrderHistoryDao, HistoryRecorder, ManagerStore, ...       (JDBC)
  security/   ManagerAuth                                                          (password hashing)
  net/        OrderServer, ClientHandler, TableRegistry, Protocol                  (TCP server)
  waiter/     WaiterApp, WaiterFrame, WaiterConnection, WaiterOrdersModel          (TCP client)
  ui/         KitchenRushApp (main), MainFrame, the four pages, Theme, dialogs     (Swing)
  app/        ConsoleDemo                                                          (threading without GUI)
```

## Known limitations

- **A cook can block on a station.** A cook first takes an order, then waits for its station. If three burgers come in a row, two cooks wait for the Grill even if fries are waiting for the free Fryer. This keeps the locking simple and easy to reason about, and it's visible on the Stations page.
- **Order numbers restart** at #1 every time the app starts. The database keeps its own ids, so history isn't mixed up.
- **The History page doesn't record which waiter or table placed an order.** That's only shown on the live order board.
- **SHA-256 repeated 100,000 times** is used to show the idea of salting and slow hashing with the standard library. A real product should use a dedicated password hashing algorithm such as PBKDF2, bcrypt or Argon2.
- **The waiter connection isn't encrypted** (plain TCP). It's meant for one computer or a trusted local network.

## Outside libraries

Everything else uses only the Java standard library.

| Library | Version | Used for | License |
|---|---|---|---|
| [FlatLaf](https://www.formdev.com/flatlaf/) (`com.formdev:flatlaf`) | 3.7.2 | Modern look-and-feel for Swing (rounded cards, dark/light themes) | Apache License 2.0 |
| [SQLite JDBC](https://github.com/xerial/sqlite-jdbc) (`org.xerial:sqlite-jdbc`) | 3.54.1.0 | JDBC driver for the local SQLite database file | Apache License 2.0 |

Build only: the Maven [Exec plugin](https://www.mojohaus.org/exec-maven-plugin/) (`org.codehaus.mojo:exec-maven-plugin` 3.5.0) for running the apps with `mvn exec:java`.
