---
title: Using storage connectors
versions: [0.1.0, 0.1.1]
source: https://github.com/atmenterprise/storage-connectors
---

# Using storage connectors

## Download a connector bundle

Source: https://github.com/atmenterprise/storage-connectors

Bundles (`<connector>-<version>.connector.zip`) download from the catalog at https://storage-connectors.appsthatmatter.uk or from the GitHub release, with no sign-in. Don't unzip a bundle before installing it in Koonj.

## Verify a bundle's signature

Source: https://github.com/atmenterprise/storage-connectors

Koonj checks every bundle's signature when installing it. To check one by hand (needs Java 21+):

```bash
VERSION=0.1.1
CONNECTOR=s3
BASE=https://github.com/atmenterprise/storage-connectors/releases/download/v$VERSION
curl -fLO $BASE/$CONNECTOR-$VERSION.connector.zip
curl -fLO $BASE/release-keys.pub
curl -fLO $BASE/storage-connector-bundle-$VERSION-tool.jar
java -jar storage-connector-bundle-$VERSION-tool.jar verify --trusted-keys release-keys.pub $CONNECTOR-$VERSION.connector.zip
```

The command prints the connector, its version and its SHA-256. Compare the SHA-256 with the catalog.

## Use in Koonj

Source: https://github.com/atmenterprise/storage-connectors

Koonj (releases later than 0.1.1) installs bundles from the signed catalog index or from an uploaded file. In short: trust the release key in Koonj, install the connector under **Administration → Connectors**, enable it per project, then add a storage connection. The detailed steps and error messages are in the Koonj knowledge.

## Use as a Maven dependency

Source: https://github.com/atmenterprise/storage-connectors

The Maven artifacts are on **GitHub Packages**, which asks for a token **even for public packages**. Create a GitHub token with the `read:packages` scope and add it to `~/.m2/settings.xml`:

```xml
<servers>
    <server>
        <id>github-storage-connectors</id>
        <username>YOUR_GITHUB_USER</username>
        <password>${env.GITHUB_TOKEN}</password>
    </server>
</servers>
```

Then add the repository and a connector to `pom.xml`. The artifact is `storage-connector-<connector>`:

```xml
<repositories>
    <repository>
        <id>github-storage-connectors</id>
        <url>https://maven.pkg.github.com/atmenterprise/storage-connectors</url>
    </repository>
</repositories>

<dependency>
    <groupId>uk.appsthatmatter</groupId>
    <artifactId>storage-connector-s3</artifactId>
    <version>0.1.1</version>
</dependency>
```

The `<id>` in `settings.xml` must match the repository `<id>` in `pom.xml`.

## Open a connection in Java

Source: https://github.com/atmenterprise/storage-connectors

Applications open a connector by its id with a connection configuration and credentials:

```java
var config = new ConnectionConfig("archive-1", "minio", "my-bucket", "https://minio.example.com",
        Map.of("prefix", "team-a"), AccessRole.READ_WRITE);
var credentials = CredentialMaterial.secrets("access-keys",
        Map.of("accessKeyId", accessKey, "secretAccessKey", secretKey));

try (Connector s3 = Connectors.open("s3", config, credentials, ConnectorContext.standalone("s3"))) {
    s3.write("reports/q3.pdf", input, length, StorageTier.COOL);
    s3.visitFiles("reports", file -> System.out.println(file.path() + " " + file.tier()));
}
```

`Connectors.open` validates the configuration against the connector, applies the preset's defaults and opens it. Storage tiers are `HOT`, `COOL`, `COLD` and `ARCHIVE`; each connector maps them to its provider's storage classes.

## Error reasons

Source: https://github.com/atmenterprise/storage-connectors

Failures are thrown as `StorageException`, with a `reason()` and a message that is safe to show to users.

| Reason | Usually means |
| --- | --- |
| `NOT_FOUND` | The bucket, container, folder or file doesn't exist, or the path is wrong |
| `ACCESS_DENIED` | The credentials are valid but lack permission for this location or operation |
| `CREDENTIALS` | The credentials are missing, wrong or expired |
| `COLD_STORAGE` | The object is in a cold or archive tier and must be restored by the provider before it can be read |

Check the connector's guide for the exact permissions it needs.
