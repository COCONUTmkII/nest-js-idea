import { CanActivate, ExecutionContext, Injectable } from '@nestjs/common';

@Injectable()
export class AuthGuard implements CanActivate {
    constructor(private readonly mirror: unknown) {
    }

    canActivate(context: ExecutionContext): boolean {
        return true;
    }
}
