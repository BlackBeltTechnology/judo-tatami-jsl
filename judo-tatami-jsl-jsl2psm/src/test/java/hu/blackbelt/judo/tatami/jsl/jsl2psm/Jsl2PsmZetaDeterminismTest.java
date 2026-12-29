package hu.blackbelt.judo.tatami.jsl.jsl2psm;

/*-
 * #%L
 * JUDO Tatami JSL parent
 * %%
 * Copyright (C) 2018 - 2022 BlackBelt Technology
 * %%
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0.
 *
 * This Source Code may also be made available under the following Secondary
 * Licenses when the conditions for such availability set forth in the Eclipse
 * Public License, v. 2.0 are satisfied: GNU General Public License, version 2
 * with the GNU Classpath Exception which is
 * available at https://www.gnu.org/software/classpath/license.html.
 *
 * SPDX-License-Identifier: EPL-2.0 OR GPL-2.0 WITH Classpath-exception-2.0
 * #L%
 */

import com.google.common.collect.ImmutableList;
import hu.blackbelt.judo.meta.jsl.jsldsl.runtime.JslDslModel;
import hu.blackbelt.judo.meta.jsl.runtime.JslParser;
import hu.blackbelt.judo.meta.psm.data.Attribute;
import hu.blackbelt.judo.meta.psm.data.EntityType;
import hu.blackbelt.judo.meta.psm.namespace.NamedElement;
import hu.blackbelt.judo.meta.psm.runtime.PsmModel;
import hu.blackbelt.judo.tatami.core.TransformationMode;
import hu.blackbelt.judo.tatami.core.workflow.work.TransformationContext;
import org.eclipse.emf.ecore.EObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression for JNG-6512: with parallel rule execution the PSM model sometimes lost links or whole elements without an
 * error. That loss is rare, but the element order differed in almost every parallel run, so comparing the order of a few
 * runs detects parallel execution reliably. The model must have more source elements than
 * {@code TransformationExecutor.DEFAULT_PARALLEL_THRESHOLD}, smaller models never run in parallel.
 */
class Jsl2PsmZetaDeterminismTest {

    private static final int ENTITIES = 40;
    private static final int FIELDS = 10;
    private static final int RUNS = 5;

    @Test
    void repeatedRunsGiveTheSameModelInTheSameOrder() throws Exception {
        List<String> expected = transform();
        assertEquals(ENTITIES * FIELDS, expected.stream().filter(e -> e.startsWith("Attribute:")).count());

        for (int run = 1; run < RUNS; run++) {
            assertEquals(expected, transform(), "PSM model of run " + run + " differs from the first run");
        }
    }

    private static String jsl() {
        StringBuilder jsl = new StringBuilder("model Large;\ntype string String min-size:0 max-size:128;\n");
        for (int e = 0; e < ENTITIES; e++) {
            jsl.append("entity Entity").append(e).append(" {\n");
            for (int f = 0; f < FIELDS; f++) {
                jsl.append("    field String field").append(f).append(";\n");
            }
            jsl.append("}\ntransfer Transfer").append(e).append(" (Entity").append(e).append(" mapped) {\n");
            for (int f = 0; f < FIELDS; f++) {
                jsl.append("    field String field").append(f).append(" <=> mapped.field").append(f).append(";\n");
            }
            jsl.append("}\n");
        }
        return jsl.toString();
    }

    private static List<String> transform() throws Exception {
        JslDslModel jslModel = JslParser.getModelFromStrings("Large", ImmutableList.of(jsl()));
        int sourceElements = 0;
        for (Iterator<EObject> it = jslModel.getResource().getAllContents(); it.hasNext(); it.next()) {
            sourceElements++;
        }
        assertTrue(sourceElements > 1000, "model is too small to run in parallel: " + sourceElements);

        TransformationContext context = new TransformationContext("Large");
        context.put(jslModel);
        context.put(Jsl2PsmWork.Jsl2PsmWorkParameter.jsl2PsmWorkParameter()
                .transformationMode(TransformationMode.ZETA).generateBehaviours(true).build());
        new Jsl2PsmWork(context).execute();

        List<String> elements = new ArrayList<>();
        context.getByClass(PsmModel.class).orElseThrow().getResource().getAllContents().forEachRemaining(o -> {
            String element = (o instanceof Attribute && o.eContainer() instanceof EntityType ? "Attribute" : o.eClass().getName()) + ":";
            elements.add(o instanceof NamedElement ? element + ((NamedElement) o).getName() : element);
        });
        return elements;
    }
}
