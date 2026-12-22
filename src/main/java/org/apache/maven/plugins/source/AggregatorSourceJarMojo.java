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

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.maven.api.Project;
import org.apache.maven.api.Type;
import org.apache.maven.api.model.Model;
import org.apache.maven.api.plugin.MojoException;
import org.apache.maven.api.plugin.annotations.Execute;
import org.apache.maven.api.plugin.annotations.Mojo;

/**
 * Aggregate sources for all modules in an aggregator project.
 *
 * @since 2.0.3
 */
@Mojo(name = "aggregate", defaultPhase = "package", aggregator = true)
@Execute(phase = "generate-sources")
public class AggregatorSourceJarMojo extends SourceJarMojo {
    /**
     * {@inheritDoc}
     */
    @Override
    protected void doExecute() throws MojoException {
        String type = getProject().getPackaging().type().id();
        if (!Type.POM.equals(type)) {
            // an execution declared in an aggregator POM is inherited by its modules
            getLog().info("Skipping aggregate goal for " + getProject().getId() + " with [" + type + "] packaging.");
            return;
        }
        packageSources(ownProjects());
    }

    /**
     * This project and the subprojects below it. The other projects of the session are left out, so that the
     * archive does not depend on what else is built at the same time.
     */
    private List<Project> ownProjects() {
        Set<Project> own = new HashSet<>();
        collect(getProject(), own);
        // keep the build order of the session
        return reactorProjects.stream().filter(own::contains).collect(Collectors.toList());
    }

    @SuppressWarnings("deprecation") // POMs with model version 4.0.0 declare modules
    private void collect(Project parent, Set<Project> own) {
        if (!own.add(parent)) {
            return;
        }
        Model model = parent.getModel();
        Stream.concat(model.getSubprojects().stream(), model.getModules().stream())
                .map(name -> parent.getBasedir().resolve(name).normalize())
                .forEach(path -> reactorProjects.stream()
                        // a subproject is declared by its directory or by its POM file
                        .filter(p -> path.equals(p.getBasedir()) || path.equals(p.getPomPath()))
                        .forEach(p -> collect(p, own)));
    }
}
