import { CanActivate, ExecutionContext } from '@nestjs/common';

export class <warning descr="Guard is not applied anywhere"><warning descr="Enhancer with constructor dependencies is missing @Injectable()">AuthGuard</warning></warning> implements CanActivate {
    constructor(private readonly mirror: unknown) {}
    canActivate(context: ExecutionContext): boolean {
        return true;
    }
}
