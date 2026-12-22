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

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.apache.maven.api.Packaging;
import org.apache.maven.api.Project;
import org.apache.maven.api.Type;
import org.apache.maven.api.model.Model;
import org.apache.maven.api.plugin.Log;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AggregatorSourceJarMojoTest {

    /**
     * Records the projects handed to {@code packageSources} instead of building an archive, so the test can tell
     * whether the goal did its work or skipped.
     */
    private static class RecordingAggregatorSourceJarMojo extends AggregatorSourceJarMojo {
        private List<Project> packagedProjects;

        @Override
        protected void packageSources(List<Project> theProjects) {
            packagedProjects = theProjects;
        }
    }

    @Test
    void testPomPackagingPackagesOnlyItsOwnSubprojects() {
        Log log = mock(Log.class);
        RecordingAggregatorSourceJarMojo mojo = mojoWithPackaging(Type.POM, log);
        Path basedir = Paths.get("aggregate").toAbsolutePath();
        Model model = Model.newBuilder()
                .subprojects(Collections.singletonList("child"))
                .build();
        when(mojo.project.getBasedir()).thenReturn(basedir);
        when(mojo.project.getModel()).thenReturn(model);
        Project child = project(basedir.resolve("child"));
        Project unrelated = project(basedir.resolveSibling("unrelated"));
        mojo.reactorProjects = Arrays.asList(mojo.project, child, unrelated);

        mojo.doExecute();

        assertEquals(Arrays.asList(mojo.project, child), mojo.packagedProjects);
        verifyNoInteractions(log);
    }

    private static Project project(Path basedir) {
        Project project = mock(Project.class);
        when(project.getBasedir()).thenReturn(basedir);
        when(project.getModel()).thenReturn(Model.newInstance());
        return project;
    }

    /**
     * The modules of an aggregator inherit its execution, so non-POM packaging is skipped, not failed.
     */
    @Test
    void testNonPomPackagingIsSkipped() {
        Log log = mock(Log.class);
        RecordingAggregatorSourceJarMojo mojo = mojoWithPackaging("jar", log);

        mojo.doExecute();

        assertNull(mojo.packagedProjects, "Sources should not be packaged for non-POM packaging");
        verify(log).info(contains("[jar] packaging"));
    }

    private static RecordingAggregatorSourceJarMojo mojoWithPackaging(String type, Log log) {
        Type packagingType = mock(Type.class);
        when(packagingType.id()).thenReturn(type);

        Packaging packaging = mock(Packaging.class);
        when(packaging.type()).thenReturn(packagingType);

        Project project = mock(Project.class);
        when(project.getPackaging()).thenReturn(packaging);
        when(project.getId()).thenReturn("aggregate:1.0:pom");

        RecordingAggregatorSourceJarMojo mojo = new RecordingAggregatorSourceJarMojo();
        mojo.project = project;
        mojo.log = log;
        return mojo;
    }
}
