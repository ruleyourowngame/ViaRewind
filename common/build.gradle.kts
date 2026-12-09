plugins {
    id("via.addon_subproject")
    id("extra.fill_build_constants")
    id("via.run_viaproxy")
}

dependencies {
    compileOnly(libs.netty.all)
    compileOnly(libs.guava)
    compileOnly(libs.velocity.native)
}

// Arch: pipeline tests with ViaVersion and ViaBackwards
dependencies {
    testImplementation(libs.viaversion)
    testImplementation(libs.viabackwards)
    testImplementation(libs.netty.all)
    testImplementation(libs.guava)
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    useJUnitPlatform()
    forkEvery = 1
}
