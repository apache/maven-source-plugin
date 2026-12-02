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

import javax.inject.Inject;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.zip.ZipFile;

import org.apache.maven.api.di.Provides;
import org.apache.maven.api.plugin.testing.Basedir;
import org.apache.maven.api.plugin.testing.InjectMojo;
import org.apache.maven.api.plugin.testing.MojoParameter;
import org.apache.maven.api.plugin.testing.MojoTest;
import org.apache.maven.model.Resource;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.source.stubs.ProjectStub;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * A directory is only archived together with a file in or below it. The archive is still created again when a file is
 * deleted, and still kept when nothing changed. Git does not track empty directories, so every test creates the
 * sources that it needs. The base directory is the fixture without sources, of which only the {@code pom.xml} is
 * used: {@link ProjectStub} supplies the project, so the packaging in that file is not read.
 */
@MojoTest
class EmptyDirectoriesTest extends AbstractSourcePluginTest {

    @TempDir
    private File tempDir;

    @Inject
    private MavenProject project;

    @Provides
    @SuppressWarnings("unused")
    private MavenProject projectProvides() {
        return new ProjectStub(tempDir);
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir("/unit/project-005")
    void testEmptyDirectoriesAreLeftOut(SourceJarMojo mojo) throws Exception {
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
    @Basedir("/unit/project-005")
    void testDirectoriesWithoutIncludedFilesAreLeftOut(TestSourceJarMojo mojo) throws Exception {
        File resources = directory(tempDir, "resources");
        file(resources, "conf/app.properties");
        file(resources, "conf/local/.DS_Store");
        file(resources, "drafts/notes.txt");
        Resource resource = resource(resources);
        resource.setTargetPath("cfg");
        resource.addExclude("**/*.txt");
        project.addTestResource(resource);

        mojo.execute();

        assertJarContent(
                getTestSourceArchive(new File(tempDir, "target")),
                addMavenDescriptor("cfg/", "cfg/conf/", "cfg/conf/app.properties"));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir("/unit/project-005")
    void testDirectoriesWithFilesKeepTheirModificationTime(SourceJarMojo mojo) throws Exception {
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
    @Basedir("/unit/project-005")
    void testTargetPathOfResourcesWithoutFilesIsLeftOut(SourceJarMojo mojo) throws Exception {
        file(sourceRoot(), "App.java");
        File resources = directory(tempDir, "resources");
        directory(resources, "empty");
        Resource resource = resource(resources);
        resource.setTargetPath("docs/api");
        project.addResource(resource);

        mojo.execute();

        assertJarContent(archive(), addMavenDescriptor("App.java"));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir("/unit/project-005")
    void testDirectoryWithoutFilesHidesNothingOfAnotherRoot(SourceJarMojo mojo) throws Exception {
        File sources = sourceRoot();
        file(sources, "App.java");
        // without files below the sources: the resources, which are added later, have a file at the same path
        directory(sources, "io/example");
        // and a file with the name of this one, which the archiver would take for a duplicate of the directory
        directory(sources, "docs");
        File resources = directory(tempDir, "resources");
        file(resources, "io/example/app.properties");
        file(resources, "docs");
        project.addResource(resource(resources));

        mojo.execute();

        assertJarContent(
                archive(), addMavenDescriptor("App.java", "io/", "io/example/", "io/example/app.properties", "docs"));
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir("/unit/project-005")
    void testSourceRootWithoutFilesStillGivesAnArchive(SourceJarMojo mojo) throws Exception {
        directory(sourceRoot(), "target/generated-sources/annotations");

        mojo.execute();

        // the source directory makes for an archive as it always did, except that none of it is archived
        assertSourceArchive(new File(tempDir, "target"));
        assertJarContent(archive(), addMavenDescriptor());
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "creating a symbolic link needs privileges there")
    @InjectMojo(goal = "jar")
    @Basedir("/unit/project-005")
    void testSymbolicLinkToEmptyDirectoryIsStillArchivedAsLink(SourceJarMojo mojo) throws Exception {
        linkToEmptyDirectory(sourceRoot(), "links/shared");

        mojo.execute();

        // links are not followed by default: this one is archived as a link, whatever it points at
        assertJarContent(archive(), addMavenDescriptor("links/", "links/shared"));
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "creating a symbolic link needs privileges there")
    @InjectMojo(goal = "jar")
    @Basedir("/unit/project-005")
    void testSymbolicLinkToEmptyDirectoryKeepsTheTargetPath(SourceJarMojo mojo) throws Exception {
        File resources = directory(tempDir, "resources");
        linkToEmptyDirectory(resources, "links/shared");
        Resource resource = resource(resources);
        resource.setTargetPath("docs");
        project.addResource(resource);

        mojo.execute();

        // not followed, the link is a file of the resource directory, which keeps its target path for it
        assertJarContent(archive(), addMavenDescriptor("docs/", "docs/links/", "docs/links/shared"));
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "creating a symbolic link needs privileges there")
    @InjectMojo(goal = "jar")
    @Basedir("/unit/project-005")
    @MojoParameter(name = "followSymlinks", value = "true")
    void testFollowedSymbolicLinkToEmptyDirectoryIsLeftOut(SourceJarMojo mojo) throws Exception {
        linkToEmptyDirectory(sourceRoot(), "links/shared");

        mojo.execute();

        // followed, the link is the empty directory that it points at, which leaves its own directory without files
        assertJarContent(archive(), addMavenDescriptor());
    }

    @Test
    @Basedir("/unit/project-005")
    void testArchiveIsCreatedAgainWhenDirectoryLosesItsLastFile(
            @InjectMojo(goal = "jar") SourceJarMojo first, @InjectMojo(goal = "jar") SourceJarMojo second)
            throws Exception {
        File sources = sourceRoot();
        file(sources, "io/example/App.java");
        File only = file(sources, "io/other/Only.java");
        // The resources are added after the sources. Their directory that has always been empty is older than the
        // archive, and must not hide that io/other is newer.
        File resources = directory(tempDir, "resources");
        directory(resources, "empty");
        project.addResource(resource(resources));
        first.execute();
        assertJarContent(
                archive(),
                addMavenDescriptor("io/", "io/example/", "io/example/App.java", "io/other/", "io/other/Only.java"));

        // leaves io/other behind, which is no longer archived
        delete(only);
        second.execute();

        assertJarContent(archive(), addMavenDescriptor("io/", "io/example/", "io/example/App.java"));
    }

    @Test
    @Basedir("/unit/project-005")
    void testArchiveIsCreatedAgainWhenDirectoryLosesOneOfItsFiles(
            @InjectMojo(goal = "jar") SourceJarMojo first, @InjectMojo(goal = "jar") SourceJarMojo second)
            throws Exception {
        File sources = sourceRoot();
        file(sources, "io/example/App.java");
        File other = file(sources, "io/example/Other.java");
        first.execute();
        assertJarContent(
                archive(), addMavenDescriptor("io/", "io/example/", "io/example/App.java", "io/example/Other.java"));

        delete(other);
        second.execute();

        assertJarContent(archive(), addMavenDescriptor("io/", "io/example/", "io/example/App.java"));
    }

    @Test
    @Basedir("/unit/project-005")
    void testArchiveIsCreatedAgainWhenSourceRootLosesOneOfItsFiles(
            @InjectMojo(goal = "jar") SourceJarMojo first, @InjectMojo(goal = "jar") SourceJarMojo second)
            throws Exception {
        File sources = sourceRoot();
        file(sources, "App.java");
        File other = file(sources, "Other.java");
        first.execute();
        assertJarContent(archive(), addMavenDescriptor("App.java", "Other.java"));

        // only the source root itself, which is not an entry of the archive, tells of the deletion
        delete(other);
        second.execute();

        assertJarContent(archive(), addMavenDescriptor("App.java"));
    }

    @Test
    @Basedir("/unit/project-005")
    void testArchiveIsCreatedAgainWhenIncludesNoLongerSelectAnyFile(
            @InjectMojo(goal = "jar") SourceJarMojo first, @InjectMojo(goal = "jar") SourceJarMojo second)
            throws Exception {
        file(sourceRoot(), "App.java");
        File templates = directory(tempDir, "templates");
        File note = file(templates, "drafts/note.txt");
        Resource resource = resource(templates);
        resource.addInclude("drafts/**");
        project.addResource(resource);
        first.execute();
        assertJarContent(archive(), addMavenDescriptor("App.java", "drafts/", "drafts/note.txt"));

        // leaves drafts behind, which is all that the includes select now: the resources are no longer added
        delete(note);
        second.execute();

        assertJarContent(archive(), addMavenDescriptor("App.java"));
    }

    @Test
    @Basedir("/unit/project-005")
    void testArchiveIsCreatedAgainWhenIncludesNoLongerSelectAnything(
            @InjectMojo(goal = "jar") SourceJarMojo first, @InjectMojo(goal = "jar") SourceJarMojo second)
            throws Exception {
        file(sourceRoot(), "App.java");
        File resources = directory(tempDir, "resources");
        File only = file(resources, "app.properties");
        Resource resource = resource(resources);
        resource.addInclude("**/*.properties");
        project.addResource(resource);
        first.execute();
        assertJarContent(archive(), addMavenDescriptor("App.java", "app.properties"));

        // These includes select no directory, so no modification time tells of this. What does is that the resources
        // are still added when none of them is selected.
        Files.delete(only.toPath());
        second.execute();

        assertJarContent(archive(), addMavenDescriptor("App.java"));
    }

    @Test
    @Basedir("/unit/project-005")
    void testArchiveIsNotCreatedAgainForDirectoriesOfItsOwnAge(
            @InjectMojo(goal = "jar") SourceJarMojo first, @InjectMojo(goal = "jar") SourceJarMojo second)
            throws Exception {
        File sources = sourceRoot();
        file(sources, "App.java");
        File empty = directory(sources, "empty");
        // Resources of which the includes select nothing but an empty directory. They are not added: as a file set
        // without anything in it, they would have the archive created again in every build.
        File templates = directory(tempDir, "templates");
        File drafts = directory(templates, "drafts");
        Resource resource = resource(templates);
        resource.addInclude("drafts/**");
        project.addResource(resource);
        first.execute();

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
        second.execute();

        assertEquals(0, archive().length(), "The archive was created again");
    }

    @Test
    @InjectMojo(goal = "jar")
    @Basedir("/unit/project-005")
    void testSourceRootThatIsNotADirectoryIsStillRejected(SourceJarMojo mojo) throws Exception {
        project.addCompileSourceRoot(file(tempDir, "App.java").getAbsolutePath());

        MojoExecutionException e = assertThrows(MojoExecutionException.class, mojo::execute);
        assertEquals("Error adding directory to source archive.", e.getMessage());
    }

    private File archive() {
        return getSourceArchive(new File(tempDir, "target"));
    }

    private File sourceRoot() throws IOException {
        File sources = directory(tempDir, "java");
        project.addCompileSourceRoot(sources.getAbsolutePath());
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

    private static Resource resource(File directory) {
        Resource resource = new Resource();
        resource.setDirectory(directory.getAbsolutePath());
        return resource;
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
