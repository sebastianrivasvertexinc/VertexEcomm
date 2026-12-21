
# Vertex e-Commerce 0.X (for java 1.8 +)
-------------------

[![last_version](https://img.shields.io/badge/last_version-v2.17.0-blue.svg?style=flat)](https://github.com/shopizer-ecommerce/shopizer/tree/2.17.0)
[![Official site](https://img.shields.io/website-up-down-green-red/https/shields.io.svg?label=official%20site)](http://www.shopizer.com/)
[![Docker Pulls](https://img.shields.io/docker/pulls/shopizerecomm/shopizer.svg)](https://hub.docker.com/r/shopizerecomm/shopizer)
[![stackoverflow](https://img.shields.io/badge/shopizer-stackoverflow-orange.svg?style=flat)](http://stackoverflow.com/questions/tagged/shopizer)
[![CircleCI](https://circleci.com/gh/shopizer-ecommerce/shopizer.svg?style=svg)](https://circleci.com/gh/shopizer-ecommerce/shopizer)


Java open source e-commerce software

- Headless commerce
- Shopping cart
- Catalogue
- Search
- Checkout
- Administration
- REST API

See the demo (jsp):
-------------------
http://aws-demo.shopizer.com:8080/

See the demo (React):
-------------------
Available soon


Get the code:
-------------------
Clone the repository:
     
	 $ git clone https://github.com/sebastianrivasvertexinc/VertexEcomm.git

If this is your first time using Github, review http://help.github.com to learn the basics.

You can also download the zip file containing the code from https://github.com/sebastianrivasvertexinc/VertexEcomm 

## Smart Categorization in the product editor

For recommendations, go to **Tax Configuration → Smart Categorization** for the current store and save its Smart Categorization client ID, secret, and identifier type. The product tile links to these settings for users with tax permissions. Server-managed recommendation credentials take precedence for the store named below.

For O Series lookup and publishing, save the Vertex HTTPS site address or configuration API URL in **Tax Configuration → O Series Tax Configuration**. Under **Address Routing**, use **Find taxpayers** to search by exact code or name, or leave the search blank to browse. Choose an active taxpayer and click **Save taxpayer and routing**. All stores use its ID for mappings and its company code for O Series quotes and orders. Until you select a taxpayer, checkout uses the DEFAULT store name as its company code. You can leave each origin empty or map it independently. A named physical origin still supplies the merchant for e-invoicing. Leave both configuration credential fields blank to use the store’s saved calculation credentials when both API addresses are on the same Vertex host. Enter dedicated credentials if the calculation credentials lack permission to read taxpayers and categories, create drivers, or create and delete mappings. The following server settings support centrally managed connections. A populated store O Series connection takes precedence over the server connection.

| Variable | Value |
| --- | --- |
| `VERTEX_PRODUCT_STORE_CODE` | Shop store code authorized to use these Vertex accounts |
| `VERTEX_SMART_CATEGORIZATION_CLIENT_ID`, `VERTEX_SMART_CATEGORIZATION_CLIENT_SECRET` | Optional server-managed Smart Categorization credentials |
| `VERTEX_OSERIES_CLIENT_ID`, `VERTEX_OSERIES_CLIENT_SECRET` | O Series credentials with permission to read categories and create drivers and mappings |
| `VERTEX_OSERIES_CONFIG_URL` | Tenant configuration API base ending in `/tax-config-api/config/v2` |
| `VERTEX_OSERIES_TAXPAYER_ID` | O Series taxpayer UUID corresponding to the seller on the store's transactions |

The identifier type in Tax Configuration must match the Smart Categorization account. With server-managed credentials, `VERTEX_SMART_CATEGORIZATION_IDENTIFIER_TYPE` can explicitly override the store setting. For types other than SKU, enter the corresponding product identifier in the Smart Categorization tile. Both integrations default to Vertex Cloud's token caching endpoint and VERX audience. For a different deployment, set `VERTEX_OSERIES_TOKEN_URL`, `VERTEX_OSERIES_AUDIENCE`, or `VERTEX_OSERIES_SCOPE` as appropriate. The Smart Categorization settings also accept `TOKEN_URL`, `AUDIENCE`, and `SCOPE` with the `VERTEX_SMART_CATEGORIZATION_` prefix.

Turn on **Use Smart Categorization** and select **Get recommendation**. The product editor checks the job status while Vertex categorizes the product. Vertex saves the job and its results in Smart Categorization. Find the recommended category or enter an exact O Series name or code, then review the qualifying conditions. Save the product before publishing. **SKU only** maps the Product driver with the saved Shopizer SKU as its code. **SKU and product name** also maps a Product Class driver whose code is the saved product name. When an older SKU-only mapping already points to the chosen category, Shopizer keeps it and adds the combined mapping from the publish date. If Vertex rejects a historical replacement, end-date the conflicting mapping in O Series before the replacement takes effect, then retry publishing in Shopizer.

The storefront themes and admin share the locally hosted Bootstrap 5.3.9 stylesheet and JavaScript bundle. Use the Bootstrap 5 component classes and `data-bs-*` attributes in JSPs. `shopizer-bootstrap.css` supplies layout and form styles for older Shopizer markup used by the themes.

## Java 25 and the demo database

Set `JAVA_HOME` to a Java 25 JDK and build with `./mvnw package` or `mvnw.cmd package` from the repository root. The Docker image runs the WAR on Tomcat 11.0.27 with Eclipse Temurin 25. Deploy the WAR to a Servlet 6.1 container such as Tomcat 11. In IntelliJ, set the project SDK and Maven runner JRE to Java 25. The API reference is available at `/swagger-ui.html` and `/v3/api-docs`.

On Windows, you can put the absolute path to your Java 25 JDK in `.mvn/java-home` and run `./mvnw.cmd package` from PowerShell. The wrapper uses that JDK for this checkout, and Git ignores the local file.

To run the packaged app on Windows while rebuilding, copy `sm-shop/target/ROOT.war` outside `target` and launch that copy from `sm-shop`. Windows locks the running WAR, so Maven needs a separate path for its build output.

Stop the packaged app before starting IntelliJ’s `shopizer [spring-boot:run...] DEBUG` configuration. Both launch methods use port 8080 and the same local database. The DEBUG configuration also listens for a debugger on port 5005.

The checked-in demo database uses the H2 1.4 PageStore format. Create a copy in a separate working directory, then export it with H2 1.4.200 and import into a fresh H2 2.5.252 database. These commands use the demo database credentials and assume both JARs and the copy are in that directory.

```sh
java -cp h2-1.4.200.jar org.h2.tools.Script -url "jdbc:h2:file:./SALESMANAGER;IFEXISTS=TRUE;MV_STORE=FALSE" -user test -password password -script demo-export.sql
java -cp h2-2.5.252.jar org.h2.tools.RunScript -url "jdbc:h2:file:./SALESMANAGER;MODE=LEGACY;NON_KEYWORDS=VALUE" -user test -password password -script demo-export.sql -options FROM_1X
```

For IntelliJ's `sm-shop` Maven `spring-boot:run` configurations, copy the resulting `SALESMANAGER.mv.db` into `sm-shop/` before starting the application. Use the converted file alongside the original `SALESMANAGER.h2.db`. A Maven `clean install` builds the WAR and runs the tests, but does not convert the local database.

Run the WAR from the directory containing the resulting `SALESMANAGER.mv.db`. For the Docker image built from `sm-shop/Dockerfile`, mount a writable copy at `/usr/local/tomcat/SALESMANAGER.mv.db`. Keep database exports outside version control because they contain store data and configuration.

The WAR allows multipart uploads up to 10 MiB per file and 32 MiB per request. The embedded Tomcat connector allows 256 parts so multilingual admin forms can submit alongside files. For an external Tomcat deployment, set `maxPartCount="256"` and `maxSwallowSize="33554432"` on its HTTP connector to match the embedded settings.

## CMS cache upgrade to Infinispan 14

Infinispan 14 stores CMS assets under an `infinispan14` subdirectory of `config.cms.store.location` and `config.cms.files.location`. The repository includes converted copies of the demo stores. Upgrade any deployment-specific stores before starting the new WAR.

1. Stop the application and copy the legacy `.dat` files to a staging directory. Keep their filenames and retain the originals for rollback.
2. Extract `WEB-INF/lib` from the legacy WAR and the upgraded WAR into separate directories named `legacy` and `upgraded`. Run the following commands with Java 25 from the repository root. The export uses the legacy libraries to read the staging copy. The import uses the upgraded libraries and writes to a fresh directory.

   ```sh
   java -cp "legacy/WEB-INF/lib/*" tools/cms-cache-migration/ExportCmsCache.java staging/StoreRepository.dat staging/store.export
   java -cp "upgraded/WEB-INF/lib/*" tools/cms-cache-migration/ImportCmsCache.java staging/store.export staging/store-converted
   ```

3. Repeat for `DownlaodRepository.dat` (the existing spelling) and `FilesRepository.dat` if present, using a fresh export file and staging directory each time. The importer reopens the converted store and checks its contents against the export.
4. Copy each verified `.dat` file into the `infinispan14` subdirectory beside its original. Preserve any existing Infinispan 14 data if this is a retry. Start the upgraded application after all the stores are in place.

## Contributing

Contributions are always welcome😁!

- Fork the Project🍴
- Make Changes
- Push your commits to the forked repo
- Make a Pull Request
- Kindly wait for it to be merged
- Buy yourself a ☕ if it's merged🎉

To build the application:
-------------------	
From the command line:

	$ cd VertexEcomm
	$ mvnw clean install
	

Run the application from Tomcat 
-------------------
copy sm-shop/target/ROOT.war to tomcat or any other application server deployment dir

Increase heap space to 1024 m

### Heap space configuration in Tomcat:


If you are using Tomcat, edit catalina.bat for windows users or catalina.sh for linux / Mac users

	in Windows
	set JAVA_OPTS="-Xms1024m -Xmx1024m"
	
	in Linux / Mac
	export JAVA_OPTS="-Xms1024m -Xmx1024m"

Run the application from Spring boot 
-------------------

       $ cd sm-shop
       $ mvnw spring-boot:run

Run the application from Spring boot in eclipse
-------------------

Right click on com.salesmanager.shop.application.ShopApplication

run as Java Application

Run the application from Spring boot in IntelliJ
-------------------

In Run/Debug Configurations, set to the option Working directory the path of the sm-shop project

run ShopApplication

Run Docker image with working demo
-------------------

	docker run -p 80:8080 shopizerecomm/shopizer:latest


### Access the application:
-------------------

Access the deployed web application at: http://localhost:8080/

Access the admin section at: http://localhost:8080/admin

username : admin@shopizer.com

password : password

The instructions above will let you run the application with default settings and configurations.
Please read the instructions on how to connect to MySQL, configure an email server and configure other subsystems


### Documentation:
-------------------

Documentation available <http://documentation.shopizer.com>

ChatOps <https://shopizer.slack.com>  - Join our Slack channel https://shopizer-slackin.herokuapp.com/

More information is available on shopizer web site here <http://www.shopizer.com>

### Participation:
-------------------

If you have interest in giving feedback or for participating to Shopizer project in any way
Feel to use the contact form <http://www.shopizer.com/contact.html> and share your email address
so we can send an invite to our Slack channel

### How to Contribute:
-------------------
Fork the repository to your GitHub account

Clone from fork repository
-------------------

       $ git clone https://github.com/yourusername/shopizer.git

Build application according to steps provided above

Synchronize lastest version with the upstream
-------------------

       $ git remote add upstream https://github.com/yourusername/shopizer.git
	   $ git pull upstream 2.17.0

Create new branch in your repository
-------------------

	   $ git checkout -b branch-name


Check your branch status before commit to the branch
-------------------

	   $ git status 
	   $ git commit 

Push changes to GitHub
-------------------

	   $ git push -u origin HEAD



------------------------------------------------------------------------
FRENCH
------------------------------------------------------------------------

Shopizer (pour java 1.8 +)
-------------------

[![last_version](https://img.shields.io/badge/last_version-v2.12.0-blue.svg?style=flat)](https://github.com/sebastianrivasvertexinc/VertexEcomm/tree/2.12.0)
[![Official site](https://img.shields.io/website-up-down-green-red/https/shields.io.svg?label=official%20site)](http://www.shopizer.com/)
[![Docker Pulls](https://img.shields.io/docker/pulls/shopizerecomm/shopizer.svg)](https://hub.docker.com/r/shopizerecomm/shopizer)
[![stackoverflow](https://img.shields.io/badge/shopizer-stackoverflow-orange.svg?style=flat)](http://stackoverflow.com/questions/tagged/shopizer)


Logiciel de commerce électronique open source Java

- Panier
- Catalogue
- Chercher
- Check-out
- Administration
- API REST

Voir la démo (jsp):
-------------------
http://aws-demo.shopizer.com:8080/

Voir la démo (angular):
-------------------
Bientôt disponible


Obtenez le code:
-------------------
Clonez le référentiel:
     
	 $ git clone https://github.com/sebastianrivasvertexinc/VertexEcomm.git

Si c'est la première fois que vous utilisez Github, consultez  http://help.github.com to learn the basics.

 Vous pouvez également télécharger le fichier zip contenant le code depuis https://github.com/sebastianrivasvertexinc/VertexEcomm 

Pour créer l'application:
-------------------	
Depuis la ligne de commande:

	$ cd VertexEcomm
	$ mvnw clean install
	

Exécutez l'application depuis Tomcat
-------------------
copier sm-shop / target / ROOT.war vers tomcat ou tout autre répertoire de déploiement du serveur d'applications

Augmenter l'espace du tas à 1024 m （Heap space)

### Configuration de l'espace de tas dans Tomcat (Heap space):


Si vous utilisez Tomcat, modifiez catalina.bat pour les utilisateurs Windows ou catalina.sh pour les utilisateurs Linux / Mac

	sous Windows
	set JAVA_OPTS="-Xms1024m -Xmx1024m"
	
	sous Linux / Mac
	export JAVA_OPTS="-Xms1024m -Xmx1024m"

Exécutez l'application à partir de Spring Boot
-------------------

       $ cd sm-shop
       $ mvnw spring-boot:run

Exécutez l'application à partir de Spring Boot dans eclipse
-------------------

Faites un clic droit sur com.salesmanager.shop.application.ShopApplication

exécuter en tant qu'application Java

### Accédez à l'application:
-------------------

Accédez à l'application Web déployée à l'adresse: http: //localhost:8080/

Accédez à la section d'administration à l'adresse: http://localhost: 8080/admin

nom d'utilisateur: admin@shopizer.com

mot de passe: password

Les instructions ci-dessus vous permettront d'exécuter l'application avec les paramètres et configurations par défaut.
Veuillez lire les instructions pour vous connecter à MySQL, configurer un serveur de messagerie et configurer d'autres sous-systèmes


### Documentation:
-------------------

Documentation disponible sur le wiki <http://shopizer-ecommerce.github.io/shopizer/#>

ChatOps <https://shopizer.slack.com> - Rejoignez notre chaîne Slack https://shopizer-slackin.herokuapp.com/

Plus d'informations sont disponibles sur le site Web de Shopizer ici <http://www.shopizer.com>

### Participation:
-------------------

Si vous souhaitez donner votre avis ou participer de quelque manière que ce soit au projet Shopizer
N'hésitez pas à utiliser le formulaire de contact <http://www.shopizer.com/contact.html> et à partager votre adresse email
afin que nous puissions envoyer une invitation sur notre chaîne Slack



------------------------------------------------------------------------
中文版本
------------------------------------------------------------------------
Shopizer（适用于 java 1.8 +）
-------------------

[![最新版本](https://img.shields.io/badge/last_version-v2.12.0-blue.svg?style=flat)](https://github.com/sebastianrivasvertexinc/VertexEcomm/tree/2.12.0)
[![官方网站](https://img.shields.io/website-up-down-green-red/https/shields.io.svg?label=official%20site)](http://www.shopizer.com/)
[![Docker Pulls](https://img.shields.io/docker/pulls/shopizerecomm/shopizer.svg)](https://hub.docker.com/r/shopizerecomm/shopizer)
[![stackoverflow](https://img.shields.io/badge/shopizer-stackoverflow-orange.svg?style=flat)](http://stackoverflow.com/questions/tagged/shopizer)

Java开源电子商务软件 

- 购物车
- 目录
- 搜索
- 查看
- 行政
- REST API 

参阅演示（jsp）：
-------------------
http://aws-demo.shopizer.com:8080/

请参阅演示（角度）：
-------------------
即将推出


获取代码：
-------------------
克隆存储库：
     
$ git clone https://github.com/sebastianrivasvertexinc/VertexEcomm.git

如果这是您第一次使用 Github，请查看 http://help.github.com 以了解基础知识。

您还可以从 https://github.com/sebastianrivasvertexinc/VertexEcomm 下载包含代码的 zip 文件

将要构建应用程序： 

-------------------
从命令行： 

	$ cd VertexEcomm
	$ mvnw clean install

从 Tomcat 运行应用程序
-------------------
将 sm-shop/target/ROOT.war 复制到 tomcat 或任何其他应用服务器部署目录

将堆空间增加到 1024 m 

###Tomcat中的堆空间配置：


如果您使用 Tomcat，请为 windows 用户编辑 catalina.bat 或为 linux / Mac 用户编辑 catalina.sh

在 Windows 中
设置 JAVA_OPTS="-Xms1024m -Xmx1024m"

在 Linux / Mac 中
导出 JAVA_OPTS="-Xms1024m -Xmx1024m"

从 Spring Boot 运行应用程序
-------------------

        $ cd sm-shop
        $ mvnw spring-boot:run

在 Eclipse 中从 Spring Boot 运行应用程序
-------------------

右键单击 com.salesmanager.shop.application.ShopApplication

作为 Java 应用程序运行 

### 访问应用程序：
-------------------

访问已部署的 Web 应用程序：http://localhost:8080/

访问管理部分：http://localhost:8080/admin

用户名：admin@shopizer.com

密码：password

上述说明将让您使用默认设置和配置运行应用程序。
请阅读有关如何连接到 MySQL、配置电子邮件服务器和配置其他子系统的说明


### 文档：
-------------------

可从 wiki <http://shopizer-ecommerce.github.io/shopizer/#> 获得的文档

ChatOps <https://shopizer.slack.com> - 加入我们的 Slack 频道 https://shopizer-slackin.herokuapp.com/

更多信息可在此处的购物者网站上获得 <http://www.shopizer.com>

### 参与：
-------------------

如果您有兴趣提供反馈或以任何方式参与 Shopizer 项目
请使用联系表 <http://www.shopizer.com/contact.html> 并分享您的电子邮件地址
这样我们就可以邀请您进入我们的 Slack 频道

