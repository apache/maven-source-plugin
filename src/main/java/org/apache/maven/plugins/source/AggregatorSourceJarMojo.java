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
import javax.inject.Named;

import java.util.Collections;
import java.util.List;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Execute;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.project.MavenProject;
import org.apache.maven.project.MavenProjectHelper;
import org.codehaus.plexus.archiver.jar.JarArchiver;

/**
 * Aggregate sources for all modules in an aggregator project.
 *
 * @since 2.0.3
 */
@Mojo(name = "aggregate", defaultPhase = LifecyclePhase.PACKAGE, aggregator = true, threadSafe = true)
@Execute(phase = LifecyclePhase.GENERATE_SOURCES)
public class AggregatorSourceJarMojo extends SourceJarMojo {
    @Inject
    public AggregatorSourceJarMojo(MavenProjectHelper projectHelper, @Named("jar") JarArchiver jarArchiver) {
        super(projectHelper, jarArchiver);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void execute() throws MojoExecutionException {
        if ("pom".equals(getProject().getPackaging())) {
            packageSources(collectedProjects());
        }
    }

    /**
     * The modules collected under this project, i.e. its own descendants in the reactor. Unlike the full list
     * of reactor projects, which covers every project in the whole build, this does not change
     * depending on what else happens to be in the reactor, so the resulting archive is the same whether this
     * project is built standalone or as part of a larger multi-level reactor.
     */
    private List<MavenProject> collectedProjects() {
        List<MavenProject> collected = getProject().getCollectedProjects();
        return collected == null ? Collections.emptyList() : collected;
    }
}
