/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.maven.plugins.source;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.apache.maven.api.Language;
import org.apache.maven.api.ProjectScope;
import org.apache.maven.api.SourceRoot;
import org.apache.maven.api.Version;
import org.apache.maven.api.di.Provides;
import org.apache.maven.api.services.ProjectManager;
import org.apache.maven.impl.DefaultSourceRoot;
import org.apache.maven.impl.InternalSession;
import org.apache.maven.testing.plugin.Basedir;
import org.apache.maven.testing.plugin.InjectMojo;
import org.apache.maven.testing.plugin.MojoTest;
import org.apache.maven.testing.plugin.stubs.SessionMock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.apache.maven.testing.plugin.MojoExtension.getBasedir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Every source directory has an {@code App.java} whose content is the name of the directory.
 */
@MojoTest
class MultiReleaseTest extends AbstractSourcePluginTestCase {

    private static final String PROJECT = "empty-directories";

    private static final String BASEDIR = "${basedir}/target/test-classes/unit/" + PROJECT;

    @TempDir
    private Path tempDir;

    private final List<SourceRoot> sourceRoots = new ArrayList<>();

    private final Map<String, String> properties = new TreeMap<>();

    @Provides
    @SuppressWarnings("unused")
    InternalSession createSession() {
        InternalSession session = SessionMock.getMockSession("target/local-repo");
        ProjectManager projectManager = mock(ProjectManager.class);
        when(session.getService(ProjectManager.class)).thenReturn(projectManager);
        when(session.getEffectiveProperties(any())).thenReturn(properties);
        when(projectManager.getEnabledSourceRoots(any(), any(), any())).thenAnswer(iom -> Stream.empty());
        for (ProjectScope scope : List.of(ProjectScope.MAIN, ProjectScope.TEST)) {
            when(projectManager.getEnabledSourceRoots(any(), eq(scope), eq(Language.JAVA_FAMILY)))
                    .thenAnswer(iom -> sourceRoots.stream().filter(root -> root.scope() == scope));
        }
        return session;
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void lowestVersionIsTheBase(AbstractSourceJarMojo mojo) throws Exception {
        source(ProjectScope.MAIN, "java21", "21");
        source(ProjectScope.MAIN, "java", "9");

        mojo.execute();

        assertEquals(
                Map.of("App.java", "java", "META-INF/versions/21/App.java", "java21"),
                sources(getSourceArchive(targetDir(), PROJECT)));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void compilerReleaseIsTheDefaultVersion(AbstractSourceJarMojo mojo) throws Exception {
        properties.put("maven.compiler.release", "17");
        source(ProjectScope.MAIN, "java", null);
        source(ProjectScope.MAIN, "java21", "21");

        mojo.execute();

        assertEquals(
                Map.of("App.java", "java", "META-INF/versions/21/App.java", "java21"),
                sources(getSourceArchive(targetDir(), PROJECT)));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void unknownDefaultVersionIsTheBase(AbstractSourceJarMojo mojo) throws Exception {
        properties.put("maven.compiler.release", "jdk17");
        source(ProjectScope.MAIN, "java", null);
        source(ProjectScope.MAIN, "java21", "21");

        mojo.execute();

        assertEquals(
                Map.of("App.java", "java", "META-INF/versions/21/App.java", "java21"),
                sources(getSourceArchive(targetDir(), PROJECT)));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void generatedSourcesDoNotChangeTheBase(AbstractSourceJarMojo mojo) throws Exception {
        properties.put("maven.compiler.release", "17");
        source(ProjectScope.MAIN, "java", "21");
        generatedSource("Generated.java");

        mojo.execute();

        assertEquals(
                Map.of("App.java", "java", "Generated.java", "generated"),
                sources(getSourceArchive(targetDir(), PROJECT)));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void invalidReleasePropertyIsIgnored(AbstractSourceJarMojo mojo) throws Exception {
        properties.put("maven.compiler.release", "jdk17");
        source(ProjectScope.MAIN, "java", null);

        mojo.execute();

        assertEquals(Map.of("App.java", "java"), sources(getSourceArchive(targetDir(), PROJECT)));
    }

    @Test
    @InjectMojo(goal = "test-jar")
    @Basedir(BASEDIR)
    void testSourcesHaveTheirOwnBase(AbstractSourceJarMojo mojo) throws Exception {
        source(ProjectScope.MAIN, "java", "9");
        source(ProjectScope.TEST, "test", "17");
        source(ProjectScope.TEST, "test21", "21");

        mojo.execute();

        assertEquals(
                Map.of("App.java", "test", "META-INF/versions/21/App.java", "test21"),
                sources(getTestSourceArchive(targetDir(), PROJECT)));
    }

    @Test
    @InjectMojo(goal = "test-jar")
    @Basedir(BASEDIR)
    void testReleaseIsTheDefaultVersionOfTests(AbstractSourceJarMojo mojo) throws Exception {
        properties.put("maven.compiler.release", "17");
        properties.put("maven.compiler.testRelease", "21");
        source(ProjectScope.TEST, "test", null);
        source(ProjectScope.TEST, "test17", "17");

        mojo.execute();

        assertEquals(
                Map.of("App.java", "test17", "META-INF/versions/21/App.java", "test"),
                sources(getTestSourceArchive(targetDir(), PROJECT)));
    }

    private void source(ProjectScope scope, String name, String release) throws IOException {
        source(scope, tempDir.resolve(name), "App.java", name, release);
    }

    /**
     * Adds the directory that maven-compiler-plugin registers for the output of annotation processors.
     */
    private void generatedSource(String file) throws IOException {
        Path directory = targetDir().toPath().resolve("generated-sources/annotations");
        source(ProjectScope.MAIN, directory, file, "generated", null);
    }

    private void source(ProjectScope scope, Path directory, String file, String content, String release)
            throws IOException {
        Files.deleteIfExists(getSourceArchive(targetDir(), PROJECT).toPath());
        Files.deleteIfExists(getTestSourceArchive(targetDir(), PROJECT).toPath());
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(file), content);
        Version version = null;
        if (release != null) {
            version = mock(Version.class);
            when(version.toString()).thenReturn(release);
        }
        sourceRoots.add(new DefaultSourceRoot(
                scope, Language.JAVA_FAMILY, null, version, directory, null, null, false, null, true));
    }

    private static Map<String, String> sources(File archive) throws IOException {
        Map<String, String> result = new TreeMap<>();
        try (ZipFile zip = new ZipFile(archive)) {
            for (ZipEntry entry : zip.stream().toList()) {
                if (entry.getName().endsWith(".java")) {
                    result.put(
                            entry.getName(),
                            new String(zip.getInputStream(entry).readAllBytes()));
                }
            }
        }
        return result;
    }

    private static File targetDir() {
        return new File(getBasedir(), "target");
    }
}
