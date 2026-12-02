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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import org.codehaus.plexus.archiver.util.DefaultFileSet;
import org.codehaus.plexus.components.io.fileselectors.FileInfo;
import org.codehaus.plexus.components.io.fileselectors.FileSelector;
import org.codehaus.plexus.components.io.functions.FileSupplier;
import org.codehaus.plexus.components.io.resources.PlexusIoFileResourceCollection;
import org.codehaus.plexus.components.io.resources.PlexusIoResource;

/**
 * The directories below the source directories that have no file to archive in or below them, because there is no
 * file at all or because every file is excluded. They are left out of the archive: they say nothing about the
 * sources, and an empty one, which Git does not track, makes the archive differ from the one that a fresh checkout
 * gives.
 * <p>
 * {@link DefaultFileSet#includeEmptyDirs(boolean)} is of no help here. It takes every directory out of the file set,
 * the ones with files too. The archiver still writes an entry for every directory with a file in or below it, but it
 * no longer notices that a file was deleted since the archive was written, it writes the archive again in every build
 * when a file set has no files, and a source directory without files no longer counts as sources.
 */
final class EmptyDirectories {

    /**
     * When the newest of the directories that are left out was modified.
     */
    private long lastModified;

    /**
     * Makes a file set leave out its directories without files. Its base directory stays whenever the includes select
     * it: it is what makes a source directory without files count as sources, and what the archiver compares the
     * archive with.
     *
     * @param fileSet the file set that is going to be added to the archiver
     * @return whether the file set is to be added to the archiver. It is not when directories without files below its
     *     base directory are all that it selects: as it is, it would add them, and without them it is an empty
     *     collection, for which the archiver knows no modification time and writes the archive again in every
     *     build. A file set that selects nothing at all is still added, as it always was.
     * @throws IOException if the attributes of a file or directory that the scan found cannot be read
     */
    boolean leaveOutOf(DefaultFileSet fileSet) throws IOException {
        File baseDirectory = fileSet.getDirectory();
        if (!baseDirectory.isDirectory()) {
            // left to the archiver, which refuses it
            return true;
        }

        // what the archiver is going to find: set up as AbstractArchiver.addFileSet does it
        PlexusIoFileResourceCollection resources = new PlexusIoFileResourceCollection();
        resources.setBaseDir(baseDirectory);
        resources.setIncludes(fileSet.getIncludes());
        resources.setExcludes(fileSet.getExcludes());
        resources.setCaseSensitive(fileSet.isCaseSensitive());
        resources.setUsingDefaultExcludes(fileSet.isUsingDefaultExcludes());
        resources.setFollowingSymLinks(fileSet.isFollowingSymLinks());

        Set<File> holdingFiles = new HashSet<>();
        holdingFiles.add(baseDirectory);
        List<PlexusIoResource> directories = new ArrayList<>();
        boolean anyFile = false;
        for (Iterator<PlexusIoResource> it = resources.getResources(); it.hasNext(); ) {
            PlexusIoResource resource = it.next();
            if (isDirectory(resource)) {
                directories.add(resource);
            } else {
                anyFile = true;
                File parent = file(resource).getParentFile();
                while (parent != null && holdingFiles.add(parent)) {
                    parent = parent.getParentFile();
                }
            }
        }
        if (!anyFile && directories.isEmpty()) {
            // Nothing is selected at all. As always, that is left to the archiver, which then writes the archive again
            // in every build: with includes that select no directory, nothing else tells it that a file was deleted.
            return true;
        }

        boolean anythingLeft = anyFile;
        for (PlexusIoResource directory : directories) {
            if (holdingFiles.contains(file(directory))) {
                anythingLeft = true;
            } else {
                // counts also when the file set is not added in the end
                lastModified = Math.max(lastModified, directory.getLastModified());
            }
        }
        if (!anythingLeft) {
            return false;
        }
        if (!anyFile) {
            // Only the base directory is left. Without a prefix it is not an entry of the archive, as with every file
            // set that is added without one.
            fileSet.setPrefix(null);
        }

        // only what holds files by now: a directory that shows up while the archive is created stays out as well
        fileSet.setFileSelectors(
                new FileSelector[] {resource -> !isDirectory(resource) || holdingFiles.contains(file(resource))});
        return true;
    }

    /**
     * Tells whether one of the directories that are left out is newer than the archive, which is the case when it has
     * just lost its last file. The archiver cannot see that: it compares the archive with what goes into it, and the
     * directory no longer does.
     * <p>
     * With a fixed output timestamp, the archiver leaves the archive file alone when its content comes out the same,
     * as it does when a directory without files was only created. The file keeps its modification time then, and the
     * archive is created again in every build until its content changes.
     *
     * @param archive the archive, which may not exist yet
     * @return whether the archive is older than one of the directories
     * @throws IOException if the modification time of the archive cannot be read
     */
    boolean anyNewerThan(File archive) throws IOException {
        return archive.isFile()
                && lastModified > Files.getLastModifiedTime(archive.toPath()).toMillis();
    }

    /**
     * A symbolic link to a directory is archived as a link when links are not followed, which makes it a file here.
     */
    private static boolean isDirectory(FileInfo resource) {
        return resource.isDirectory() && !resource.isSymbolicLink();
    }

    private static File file(FileInfo resource) {
        return ((FileSupplier) resource).getFile();
    }
}
