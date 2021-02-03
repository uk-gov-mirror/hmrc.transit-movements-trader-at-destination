/*
 * Copyright 2021 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package workers

import base.SpecBase
import models.workers.FunctionalErrorCount
import org.mockito.Mockito.when
import repositories.ArrivalMovementRepository
import play.api.inject.bind

import scala.concurrent.Future

class CountArrivalRejectionsWorkerSpec extends SpecBase {

  "startJob" - {

    val testList = List(
      FunctionalErrorCount(Some(3), Some("Something Special"), 3),
      FunctionalErrorCount(Some(6), Some("Something with Six"), 2),
      FunctionalErrorCount(Some(4), Some("Invalid2"), 1),
      FunctionalErrorCount(Some(4), Some("Invalid"), 4),
      FunctionalErrorCount(None, None, 2)
    )

    "should return the value from the repo" in {
      val mockArrivalMovementRepository = mock[ArrivalMovementRepository]
      when(mockArrivalMovementRepository.getCounterOfByErrorsByTypeAndPointer)
        .thenReturn(Future.successful(testList))
      val application = baseApplicationBuilder
        .overrides(
          bind[ArrivalMovementRepository].toInstance(mockArrivalMovementRepository)
        )
        .build()

      val worker = application.injector.instanceOf[CountArrivalRejectionsWorker]

      worker.startJob().futureValue mustBe testList
    }
  }
}
