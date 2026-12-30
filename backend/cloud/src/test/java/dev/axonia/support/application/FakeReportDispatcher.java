package dev.axonia.support.application;

import dev.axonia.support.application.port.out.ReportDispatcher;

/** Stateful fake: accepts by default, refuses once when asked, and remembers the last mail it saw. */
class FakeReportDispatcher implements ReportDispatcher {

    private ReportMail last;
    private boolean refuseNext;
    private boolean explodeNext;

    void refuseNext() {

        refuseNext = true;
    }

    /**
     * Throws a plain {@link RuntimeException} rather than {@link ReportUndeliverableException} - any other failure a
     * transport could raise, not only the one type the receipt-settling logic used to special-case.
     */
    void explodeNext() {

        explodeNext = true;
    }

    @Override
    public void dispatch(ReportMail mail) {

        last = mail;
        if (refuseNext) {
            refuseNext = false;
            throw new ReportUndeliverableException("fake refusal", new IllegalStateException("refused"));
        }
        if (explodeNext) {
            explodeNext = false;
            throw new IllegalStateException("fake unexpected failure");
        }
    }

    String lastSubject() {

        return last.subject();
    }

    String lastTo() {

        return last.to();
    }

    String lastBody() {

        return last.body();
    }
}
