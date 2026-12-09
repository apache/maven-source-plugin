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
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

import org.apache.maven.api.Language;
import org.apache.maven.api.ProjectScope;
import org.apache.maven.api.SourceRoot;
import org.apache.maven.api.di.Provides;
import org.apache.maven.api.model.Resource;
import org.apache.maven.api.services.ProjectManager;
import org.apache.maven.impl.DefaultSourceRoot;
import org.apache.maven.impl.InternalSession;
import org.apache.maven.testing.plugin.Basedir;
import org.apache.maven.testing.plugin.InjectMojo;
import org.apache.maven.testing.plugin.MojoParameter;
import org.apache.maven.testing.plugin.MojoTest;
import org.apache.maven.testing.plugin.stubs.SessionMock;
import org.codehaus.plexus.archiver.jar.JarArchiver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.apache.maven.testing.plugin.MojoExtension.getBasedir;
import static org.apache.maven.testing.plugin.MojoExtension.setVariableValueToObject;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * A directory is only archived together with a file in or below it. The archive is still created again when a file is
 * deleted, and still kept when nothing changed. Git does not track empty directories, so every test creates the
 * sources that it needs, and hands them to the mojo through the mocked {@link ProjectManager}.
 */
@MojoTest
class EmptyDirectoriesTest extends AbstractSourcePluginTestCase {

    private static final String PROJECT = "empty-directories";

    private static final String BASEDIR = "${basedir}/target/test-classes/unit/" + PROJECT;

    @TempDir
    private File tempDir;

    private final List<SourceRoot> sourceRoots = new ArrayList<>();

    private final List<SourceRoot> resources = new ArrayList<>();

    private final List<SourceRoot> testResources = new ArrayList<>();

    @Provides
    @SuppressWarnings("unused")
    InternalSession createSession() {
        InternalSession session = SessionMock.getMockSession("target/local-repo");
        ProjectManager projectManager = mock(ProjectManager.class);
        when(session.getService(ProjectManager.class)).thenReturn(projectManager);
        when(projectManager.getEnabledSourceRoots(any(), eq(ProjectScope.MAIN), eq(Language.JAVA_FAMILY)))
                .thenAnswer(iom -> sourceRoots.stream());
        when(projectManager.getEnabledSourceRoots(any(), eq(ProjectScope.MAIN), eq(Language.RESOURCES)))
                .thenAnswer(iom -> resources.stream());
        when(projectManager.getEnabledSourceRoots(any(), eq(ProjectScope.TEST), eq(Language.JAVA_FAMILY)))
                .thenAnswer(iom -> Stream.empty());
        when(projectManager.getEnabledSourceRoots(any(), eq(ProjectScope.TEST), eq(Language.RESOURCES)))
                .thenAnswer(iom -> testResources.stream());
        return session;
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void testEmptyDirectoriesAreLeftOut(AbstractSourceJarMojo mojo) throws Exception {
        File sources = sourceRoot();
        file(sources, "io/example/App.java");
        directory(sources, "io/example/empty");
        // what an IDE may leave behind below the sources
        directory(sources, "target/generated-sources/annotations");

        mojo.execute();

        assertJarContent(archive(), addMavenDescriptor("io/", "io/example/", "io/example/App.java"));
    }

    @Test
    @InjectMojo(goal = "test-jar")
    @Basedir(BASEDIR)
    void testDirectoriesWithoutIncludedFilesAreLeftOut(AbstractSourceJarMojo mojo) throws Exception {
        deleteArchives();
        File resourceDir = directory(tempDir, "resources");
        file(resourceDir, "conf/app.properties");
        file(resourceDir, "conf/local/.DS_Store");
        file(resourceDir, "drafts/notes.txt");
        testResources.add(resource(
                ProjectScope.TEST,
                Resource.newBuilder()
                        .directory(resourceDir.getAbsolutePath())
                        .targetPath("cfg")
                        .excludes(List.of("**/*.txt"))
                        .build()));

        mojo.execute();

        assertJarContent(
                getTestSourceArchive(targetDir(), PROJECT),
                addMavenDescriptor("cfg/", "cfg/conf/", "cfg/conf/app.properties"));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void testDirectoriesWithFilesKeepTheirModificationTime(AbstractSourceJarMojo mojo) throws Exception {
        File sources = sourceRoot();
        file(sources, "io/example/App.java");
        // an even second: the time of a jar entry has a resolution of two seconds
        FileTime time = FileTime.from(Instant.parse("2001-01-15T12:00:00Z"));
        Files.setLastModifiedTime(new File(sources, "io/example").toPath(), time);
        Files.setLastModifiedTime(new File(sources, "io").toPath(), time);

        mojo.execute();

        // Both are archived as they are, also io, which has its file only below it. An entry that the archiver
        // makes up for the parent directory of a file has the time of the build instead.
        try (ZipFile jar = new ZipFile(archive())) {
            assertEquals(time.toMillis(), jar.getEntry("io/").getTime());
            assertEquals(time.toMillis(), jar.getEntry("io/example/").getTime());
        }
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void testDirectoryWithoutFilesHidesNothingOfAnotherRoot(AbstractSourceJarMojo mojo) throws Exception {
        File sources = sourceRoot();
        file(sources, "App.java");
        // without files below the sources: the resources, which are added later, have a file at the same path
        directory(sources, "io/example");
        // and a file with the name of this one, which the archiver would take for a duplicate of the directory
        directory(sources, "docs");
        File resourceDir = directory(tempDir, "resources");
        file(resourceDir, "io/example/app.properties");
        file(resourceDir, "docs");
        resources.add(resource(resourceDir));

        mojo.execute();

        assertJarContent(
                archive(), addMavenDescriptor("App.java", "io/", "io/example/", "io/example/app.properties", "docs"));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void testSourceRootWithoutFilesStillGivesAnArchive(AbstractSourceJarMojo mojo) throws Exception {
        directory(sourceRoot(), "target/generated-sources/annotations");

        mojo.execute();

        // the source directory makes for an archive as it always did, except that none of it is archived
        assertSourceArchive(targetDir(), PROJECT);
        assertJarContent(archive(), addMavenDescriptor());
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "creating a symbolic link needs privileges there")
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    @MojoParameter(name = "followSymlinks", value = "true")
    void testFollowedSymbolicLinkToEmptyDirectoryIsLeftOut(AbstractSourceJarMojo mojo) throws Exception {
        linkToEmptyDirectory(sourceRoot(), "links/shared");

        mojo.execute();

        // followed, the link is the empty directory that it points at, which leaves its own directory without files
        assertJarContent(archive(), addMavenDescriptor());
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void testArchiveIsCreatedAgainWhenDirectoryLosesItsLastFile(AbstractSourceJarMojo mojo) throws Exception {
        File sources = sourceRoot();
        file(sources, "io/example/App.java");
        File only = file(sources, "io/other/Only.java");
        // The resources are added after the sources. Their directory that has always been empty is older than the
        // archive, and must not hide that io/other is newer.
        File resourceDir = directory(tempDir, "resources");
        directory(resourceDir, "empty");
        resources.add(resource(resourceDir));
        mojo.execute();
        assertJarContent(
                archive(),
                addMavenDescriptor("io/", "io/example/", "io/example/App.java", "io/other/", "io/other/Only.java"));

        // leaves io/other behind, which is no longer archived
        delete(only);
        executeAgain(mojo);

        assertJarContent(archive(), addMavenDescriptor("io/", "io/example/", "io/example/App.java"));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void testArchiveIsCreatedAgainWhenDirectoryLosesOneOfItsFiles(AbstractSourceJarMojo mojo) throws Exception {
        File sources = sourceRoot();
        file(sources, "io/example/App.java");
        File other = file(sources, "io/example/Other.java");
        mojo.execute();
        assertJarContent(
                archive(), addMavenDescriptor("io/", "io/example/", "io/example/App.java", "io/example/Other.java"));

        delete(other);
        executeAgain(mojo);

        assertJarContent(archive(), addMavenDescriptor("io/", "io/example/", "io/example/App.java"));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void testArchiveIsCreatedAgainWhenSourceRootLosesOneOfItsFiles(AbstractSourceJarMojo mojo) throws Exception {
        File sources = sourceRoot();
        file(sources, "App.java");
        File other = file(sources, "Other.java");
        mojo.execute();
        assertJarContent(archive(), addMavenDescriptor("App.java", "Other.java"));

        // only the source root itself, which is not an entry of the archive, tells of the deletion
        delete(other);
        executeAgain(mojo);

        assertJarContent(archive(), addMavenDescriptor("App.java"));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void testArchiveIsCreatedAgainWhenIncludesNoLongerSelectAnyFile(AbstractSourceJarMojo mojo) throws Exception {
        file(sourceRoot(), "App.java");
        File templates = directory(tempDir, "templates");
        File note = file(templates, "drafts/note.txt");
        resources.add(resource(
                ProjectScope.MAIN,
                Resource.newBuilder()
                        .directory(templates.getAbsolutePath())
                        .includes(List.of("drafts/**"))
                        .build()));
        mojo.execute();
        assertJarContent(archive(), addMavenDescriptor("App.java", "drafts/", "drafts/note.txt"));

        // leaves drafts behind, which is all that the includes select now, and which is no longer archived
        delete(note);
        executeAgain(mojo);

        assertJarContent(archive(), addMavenDescriptor("App.java"));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void testArchiveIsCreatedAgainWhenIncludesNoLongerSelectAnything(AbstractSourceJarMojo mojo) throws Exception {
        file(sourceRoot(), "App.java");
        File resourceDir = directory(tempDir, "resources");
        File only = file(resourceDir, "app.properties");
        resources.add(resource(
                ProjectScope.MAIN,
                Resource.newBuilder()
                        .directory(resourceDir.getAbsolutePath())
                        .includes(List.of("**/*.properties"))
                        .build()));
        mojo.execute();
        assertJarContent(archive(), addMavenDescriptor("App.java", "app.properties"));

        // These includes select no directory, not even the resource directory itself, whose modification time is
        // all that tells of this.
        delete(only);
        executeAgain(mojo);

        assertJarContent(archive(), addMavenDescriptor("App.java"));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir(BASEDIR)
    void testArchiveIsNotCreatedAgainForDirectoriesOfItsOwnAge(AbstractSourceJarMojo mojo) throws Exception {
        File sources = sourceRoot();
        file(sources, "App.java");
        File empty = directory(sources, "empty");
        // Resources of which the includes select nothing but an empty directory, so that none of them is archived.
        // That must not have the archive created again in every build.
        File templates = directory(tempDir, "templates");
        File drafts = directory(templates, "drafts");
        resources.add(resource(
                ProjectScope.MAIN,
                Resource.newBuilder()
                        .directory(templates.getAbsolutePath())
                        .includes(List.of("drafts/**"))
                        .build()));
        mojo.execute();

        // Ten seconds on, the archive is newer than all that goes into it, also where the temporary directory keeps
        // coarser file times than the build directory that the pom.xml comes from. The directories that are left
        // out get the same time: exactly as old as the archive is not newer.
        FileTime time = FileTime.fromMillis(archive().lastModified() + 10_000);
        Files.setLastModifiedTime(empty.toPath(), time);
        Files.setLastModifiedTime(drafts.toPath(), time);
        // An emptied archive shows by its length whether it is created again. Left as it was, it might not: the
        // archiver does not touch a file whose content comes out the same.
        Files.write(archive().toPath(), new byte[0]);
        Files.setLastModifiedTime(archive().toPath(), time);
        executeAgain(mojo);

        assertEquals(0, archive().length(), "The archive was created again");
    }

    /**
     * Executes the mojo once more, as a new build would: with an archiver that holds none of the files of the build
     * before.
     */
    private static void executeAgain(AbstractSourceJarMojo mojo) throws Exception {
        setVariableValueToObject(mojo, "jarArchiver", new JarArchiver());
        mojo.execute();
    }

    private static String[] addMavenDescriptor(String... entries) {
        String descriptor = "META-INF/maven/source/maven-source-plugin-test-" + PROJECT + "/";
        List<String> result = new ArrayList<>(Arrays.asList(entries));
        result.addAll(List.of(
                "META-INF/",
                "META-INF/MANIFEST.MF",
                "META-INF/maven/",
                "META-INF/maven/source/",
                descriptor,
                descriptor + "pom.properties",
                descriptor + "pom.xml"));
        return result.toArray(new String[0]);
    }

    private static File targetDir() {
        return new File(getBasedir(), "target");
    }

    private File archive() {
        return getSourceArchive(targetDir(), PROJECT);
    }

    /**
     * Deletes the archives that the test before may have left in the build directory of the fixture, which all the
     * tests share.
     */
    private void deleteArchives() throws IOException {
        Files.deleteIfExists(archive().toPath());
        Files.deleteIfExists(getTestSourceArchive(targetDir(), PROJECT).toPath());
    }

    private File sourceRoot() throws IOException {
        deleteArchives();
        File sources = directory(tempDir, "java");
        sourceRoots.add(new DefaultSourceRoot(ProjectScope.MAIN, Language.JAVA_FAMILY, sources.toPath()));
        return sources;
    }

    private void linkToEmptyDirectory(File parent, String path) throws IOException {
        File link = new File(parent, path);
        Files.createDirectories(link.getParentFile().toPath());
        Files.createSymbolicLink(link.toPath(), directory(tempDir, "shared").toPath());
    }

    /**
     * Deletes a file. Nothing but the modification time of its directory tells of that, so the time is set: the clock
     * may not have moved on since the archive was written.
     */
    private void delete(File file) throws IOException {
        Files.delete(file.toPath());
        Files.setLastModifiedTime(
                file.getParentFile().toPath(), FileTime.fromMillis(archive().lastModified() + 10_000));
    }

    private static SourceRoot resource(File directory) {
        return resource(
                ProjectScope.MAIN,
                Resource.newBuilder().directory(directory.getAbsolutePath()).build());
    }

    private static SourceRoot resource(ProjectScope scope, Resource resource) {
        return new DefaultSourceRoot(Path.of(getBasedir()), scope, resource);
    }

    private static File directory(File parent, String path) throws IOException {
        return Files.createDirectories(new File(parent, path).toPath()).toFile();
    }

    private static File file(File parent, String path) throws IOException {
        File file = new File(parent, path);
        Files.createDirectories(file.getParentFile().toPath());
        return Files.createFile(file.toPath()).toFile();
    }
}
