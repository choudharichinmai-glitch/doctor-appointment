# CarePlus

CarePlus is a Java HTTP website for doctor appointments backed by MySQL.

## Run locally

1. Create the `appointments` database in MySQL.
2. Set the MySQL credentials:

```powershell
$env:MYSQL_USER = "root"
$env:MYSQL_PASSWORD = "your-password"
```

3. Compile and start the server:

```powershell
javac -cp "mysql-connector-j-26.10.0.jar" Main.java JdbcDatabase.java
java -cp ".;mysql-connector-j-26.10.0.jar" Main
```

4. Open `http://localhost:8081`.

The demo login is `admin` / `admin123`.
