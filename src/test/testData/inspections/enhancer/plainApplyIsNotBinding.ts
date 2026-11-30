import { CanActivate } from '@nestjs/common';

export class <warning descr="Guard is not applied anywhere">PlainGuard</warning> implements CanActivate {
    canActivate(): boolean {
        return true;
    }
}

function run(fn: Function) {
    fn.apply(PlainGuard, []);
}
