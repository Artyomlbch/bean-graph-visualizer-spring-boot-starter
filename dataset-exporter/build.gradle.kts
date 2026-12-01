// Выгрузчик датасета для ГНС
// Jar подкладывается в тесты чужого проекта и при каждом подъеме контекста Spring
// пишет JSON с бинами и связями (формат описан в FORMAT.md).
// Проекты бывают на Spring Boot 2.7, 3 и 4, поэтому:
// - код компилируется под Java 17 (--release 17), а не под 25, как стартер;
// - Spring только compileOnly и версии 2.7: в jar его нет, используется Spring самого проекта,
//   а компиляция против 2.7 гарантирует, что вызываются только методы, которые есть и в 2.7.
// Граф и признаки (пакет graph стартера) не копируются руками, а берутся из исходников стартера
// при сборке, поэтому граф в датасете строится тем же кодом, что и в UI

plugins {
    java
}

group = "org.artyomlbch"
version = "0.1.0"

val springBoot2 = "2.7.18"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

// Исходники graph/** стартера копируются в build с переименованием пакета.
// Копия, а не сама папка: одна папка в двух модулях путает IntelliJ.
// Другой пакет нужен, потому что jar лежит в одном classpath с проектом: если проект сам
// подключает стартер, его классы graph/** другой версии загрузились бы вместо наших
val corePackage = "org.artyomlbch.beangraphvisualizer.visualizer.graph"
val shadedPackage = "org.artyomlbch.beangraphvisualizer.exporter.shaded.graph"
val sharedCoreRoot = layout.buildDirectory.dir("generated/shared-core")

val sharedCore by tasks.registering(Sync::class) {
    from(rootProject.file("src/main/java/" + corePackage.replace('.', '/')))
    into(sharedCoreRoot.map { it.dir(shadedPackage.replace('.', '/')) })
    filteringCharset = "UTF-8"
    filter { line: String -> line.replace(corePackage, shadedPackage) }
}

sourceSets {
    main {
        java.srcDir(files(sharedCoreRoot).builtBy(sharedCore))
    }
}

dependencies {
    compileOnly(platform("org.springframework.boot:spring-boot-dependencies:$springBoot2"))
    compileOnly("org.springframework.boot:spring-boot-autoconfigure")
    compileOnly("org.jspecify:jspecify:1.0.0")

    // тестовое приложение на Spring Boot 2.7, как у целевых проектов
    testImplementation(platform("org.springframework.boot:spring-boot-dependencies:$springBoot2"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.data:spring-data-keyvalue")
    testImplementation("javax.inject:javax.inject:1")
    testCompileOnly("org.jspecify:jspecify:1.0.0")
    // Byte Buddy из Spring Boot 2.7 не знает Java 25, на которой идут тесты, Mockito без него не работает
    testImplementation("net.bytebuddy:byte-buddy:1.18.17")
    testImplementation("net.bytebuddy:byte-buddy-agent:1.18.17")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
    options.encoding = "UTF-8"
}

tasks.jar {
    archiveBaseName = "bean-graph-dataset-exporter"
    manifest {
        attributes(
            "Implementation-Title" to "bean-graph-dataset-exporter",
            "Implementation-Version" to project.version
        )
    }
}

tasks.test {
    useJUnitPlatform()
}
